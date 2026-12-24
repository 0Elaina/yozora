package com.nep.yozora.anime.episode.service.impl;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.EpisodeVideoMapper;
import com.nep.yozora.anime.episode.model.dto.BindEpisodeVideoRequest;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;
import com.nep.yozora.anime.episode.model.vo.BindEpisodeVideoVO;
import com.nep.yozora.anime.episode.service.EpisodeVideoManageService;
import com.nep.yozora.anime.episode.support.EpisodeCacheHelper;
import com.nep.yozora.anime.episode.support.EpisodeVideoOutboxHelper;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.helper.FileAssetHelper;
import com.nep.yozora.file.api.helper.FileCleanupOutboxHelper;
import com.nep.yozora.file.api.model.enums.FileCategory;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 分集视频管理服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EpisodeVideoManageServiceImpl implements EpisodeVideoManageService {
    private final EpisodeCacheHelper episodeCacheHelper;
    private final EpisodeMapper episodeMapper;
    private final AnimeMapper animeMapper;
    private final EpisodeVideoMapper episodeVideoMapper;
    private final FileAssetHelper fileAssetHelper;
    private final FileCleanupOutboxHelper fileCleanupOutboxHelper;
    private final EpisodeVideoOutboxHelper episodeVideoOutboxHelper;
    private final IdentifierGenerator identifierGenerator;
    private final TransactionTemplate transactionTemplate;

    /**
     * 为分集绑定私有视频原片并在同一事务内通过 Outbox 触发异步 HLS 转码
     *
     * @param episodeId 分集 ID
     * @param request   绑定视频请求参数
     * @return 视频版本 ID 响应
     */
    @Override
    public BindEpisodeVideoVO bindVideo(Long episodeId, BindEpisodeVideoRequest request) {
        requireActiveEpisode(episodeId);

        if (episodeVideoMapper.exists(new LambdaQueryWrapper<EpisodeVideo>()
                .eq(EpisodeVideo::getEpisodeId, episodeId)
                .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                .isNull(EpisodeVideo::getDeletedAt))) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
        }

        // 单个私有视频原片仅允许绑定一条视频版本生命周期，禁止跨版本或删后复用
        if (episodeVideoMapper.exists(new LambdaQueryWrapper<EpisodeVideo>()
                .eq(EpisodeVideo::getSourceFileId, request.sourceFileId()))) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_FILE_INVALID, "该视频源文件已绑定其他视频版本");
        }

        // 事务外校验并原子认领私有视频原片，避免外部 RPC 占用数据库连接
        fileAssetHelper.claimPrivateAsset(
                request.sourceFileId(),
                FileCategory.VIDEO,
                AnimeApiCode.EPISODE_VIDEO_FILE_INVALID);

        OffsetDateTime now = TimeUtils.utcNow();
        EpisodeVideo episodeVideo = new EpisodeVideo();
        long videoId = identifierGenerator.nextId(episodeVideo).longValue();
        String outputPrefix = episodeVideoOutboxHelper.generateHlsOutputPrefix(videoId, now);

        episodeVideo.setId(videoId);
        episodeVideo.setEpisodeId(episodeId);
        episodeVideo.setSourceFileId(request.sourceFileId());
        episodeVideo.setAttemptCount(1);
        episodeVideo.setOutputPrefix(outputPrefix);
        episodeVideo.setStatus(EpisodeVideoStatus.PROCESSING);
        episodeVideo.setVariants(List.of());

        try {
            fileCleanupOutboxHelper.executeWithoutResultWithRollbackCompensation(
                    transactionTemplate,
                    List.of(request.sourceFileId()),
                    "bindVideo:episodeId=" + episodeId + ",videoId=" + videoId,
                    () -> {
                        episodeVideoMapper.insert(episodeVideo);
                        episodeVideoOutboxHelper.publishTranscodeRequested(
                                videoId, 1, request.sourceFileId(), outputPrefix);
                    });
        } catch (DuplicateKeyException ex) {
            if (episodeVideoMapper.exists(new LambdaQueryWrapper<EpisodeVideo>()
                    .eq(EpisodeVideo::getSourceFileId, request.sourceFileId()))) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_FILE_INVALID, "该视频源文件已绑定其他视频版本");
            }
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
        }

        log.info("管理端绑定分集视频并写入转码 Outbox 成功: operatorId={}, episodeId={}, videoId={}, sourceFileId={}, outputPrefix={}",
                AuthContext.currentAccountId(), episodeId, videoId, request.sourceFileId(), outputPrefix);
        return BindEpisodeVideoVO.builder()
                .videoId(String.valueOf(videoId))
                .build();
    }

    /**
     * 就地重试失败状态的分集视频转码任务，递增尝试版本号并通过 Outbox 重新投递
     *
     * @param episodeId 分集 ID
     * @param videoId   视频版本 ID
     */
    @Override
    public void retryVideo(Long episodeId, Long videoId) {
        requireActiveEpisode(episodeId);

        EpisodeVideo episodeVideo = episodeVideoMapper.selectOne(new LambdaQueryWrapper<EpisodeVideo>()
                .select(EpisodeVideo::getId, EpisodeVideo::getSourceFileId, EpisodeVideo::getAttemptCount,
                        EpisodeVideo::getOutputPrefix, EpisodeVideo::getStatus)
                .eq(EpisodeVideo::getId, videoId)
                .eq(EpisodeVideo::getEpisodeId, episodeId)
                .isNull(EpisodeVideo::getDeletedAt));
        if (episodeVideo == null) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_NOT_FOUND);
        }
        if (episodeVideo.getStatus() != EpisodeVideoStatus.FAILED) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_STATUS_INVALID);
        }

        if (episodeVideoMapper.exists(new LambdaQueryWrapper<EpisodeVideo>()
                .eq(EpisodeVideo::getEpisodeId, episodeId)
                .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                .ne(EpisodeVideo::getId, episodeVideo.getId())
                .isNull(EpisodeVideo::getDeletedAt))) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
        }

        // 重试前只读校验已绑定原片仍处于可用状态（不重复认领）
        fileAssetHelper.verifyAvailablePrivateAsset(
                episodeVideo.getSourceFileId(),
                FileCategory.VIDEO,
                AnimeApiCode.EPISODE_VIDEO_FILE_INVALID);

        int currentAttempt = episodeVideo.getAttemptCount() != null ? episodeVideo.getAttemptCount() : 1;
        int nextAttempt = currentAttempt + 1;
        OffsetDateTime now = TimeUtils.utcNow();

        try {
            transactionTemplate.executeWithoutResult(status -> {
                int updated = episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                        .eq(EpisodeVideo::getId, videoId)
                        .eq(EpisodeVideo::getEpisodeId, episodeId)
                        .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.FAILED)
                        .eq(EpisodeVideo::getAttemptCount, currentAttempt)
                        .isNull(EpisodeVideo::getDeletedAt)
                        .set(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                        .set(EpisodeVideo::getAttemptCount, nextAttempt)
                        .set(EpisodeVideo::getErrorMessage, null)
                        .set(EpisodeVideo::getFinishedAt, null)
                        .set(EpisodeVideo::getUpdatedAt, now));
                if (updated == 0) {
                    throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_STATUS_INVALID);
                }
                episodeVideoOutboxHelper.publishTranscodeRequested(
                        videoId, nextAttempt, episodeVideo.getSourceFileId(), episodeVideo.getOutputPrefix());
            });
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
        }

        log.info("管理端重试分集视频转码成功: operatorId={}, episodeId={}, videoId={}, attempt={}",
                AuthContext.currentAccountId(), episodeId, videoId, nextAttempt);
    }

    /**
     * 将冷却期内未删除且已就绪的视频版本切换为分集当前生效视频
     *
     * @param episodeId 分集 ID
     * @param videoId   目标视频版本 ID
     */
    @Override
    public void activateVideo(Long episodeId, Long videoId) {
        Episode switched = transactionTemplate.execute(status -> {
            Episode episode = episodeMapper.selectActiveByIdForUpdate(episodeId);
            if (episode == null) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }
            if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                    .eq(Anime::getId, episode.getAnimeId())
                    .isNull(Anime::getDeletedAt))) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }

            EpisodeVideo episodeVideo = episodeVideoMapper.selectOne(new LambdaQueryWrapper<EpisodeVideo>()
                    .select(EpisodeVideo::getId, EpisodeVideo::getStatus)
                    .eq(EpisodeVideo::getId, videoId)
                    .eq(EpisodeVideo::getEpisodeId, episodeId)
                    .isNull(EpisodeVideo::getDeletedAt));
            if (episodeVideo == null) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_NOT_FOUND);
            }
            if (episodeVideo.getStatus() != EpisodeVideoStatus.READY) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_STATUS_INVALID);
            }
            if (videoId.equals(episode.getActiveVideoId())) {
                return null;
            }

            OffsetDateTime now = TimeUtils.utcNow();
            int activated = episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                    .eq(EpisodeVideo::getId, videoId)
                    .eq(EpisodeVideo::getEpisodeId, episodeId)
                    .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.READY)
                    .isNull(EpisodeVideo::getDeletedAt)
                    .set(EpisodeVideo::getReplacedAt, null)
                    .set(EpisodeVideo::getUpdatedAt, now));
            if (activated == 0) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_STATUS_INVALID);
            }

            if (episode.getActiveVideoId() != null) {
                episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                        .eq(EpisodeVideo::getId, episode.getActiveVideoId())
                        .isNull(EpisodeVideo::getDeletedAt)
                        .set(EpisodeVideo::getReplacedAt, now)
                        .set(EpisodeVideo::getUpdatedAt, now));
            }

            episodeMapper.update(null, new LambdaUpdateWrapper<Episode>()
                    .eq(Episode::getId, episodeId)
                    .isNull(Episode::getDeletedAt)
                    .set(Episode::getActiveVideoId, videoId)
                    .set(Episode::getUpdatedAt, now));

            return episode;
        });

        if (switched == null) {
            return;
        }

        if (switched.getPublishStatus() == EpisodePublishStatus.PUBLISHED) {
            episodeCacheHelper.evictByAnime(switched.getAnimeId(), List.of(episodeId), false);
        }

        log.info("管理端切换分集生效视频完成: operatorId={}, episodeId={}, videoId={}",
                AuthContext.currentAccountId(), episodeId, videoId);
    }

    /**
     * 解绑分集当前生效视频并使其进入冷却期等待延迟回收
     *
     * @param episodeId 分集 ID
     */
    @Override
    public void unbindActiveVideo(Long episodeId) {
        Episode unbound = transactionTemplate.execute(status -> {
            Episode episode = episodeMapper.selectActiveByIdForUpdate(episodeId);
            if (episode == null) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }
            if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                    .eq(Anime::getId, episode.getAnimeId())
                    .isNull(Anime::getDeletedAt))) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }
            if (episode.getActiveVideoId() == null) {
                return null;
            }

            OffsetDateTime now = TimeUtils.utcNow();
            episodeMapper.update(null, new LambdaUpdateWrapper<Episode>()
                    .eq(Episode::getId, episodeId)
                    .isNull(Episode::getDeletedAt)
                    .set(Episode::getActiveVideoId, null)
                    .set(Episode::getUpdatedAt, now));

            episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                    .eq(EpisodeVideo::getId, episode.getActiveVideoId())
                    .isNull(EpisodeVideo::getDeletedAt)
                    .set(EpisodeVideo::getReplacedAt, now)
                    .set(EpisodeVideo::getUpdatedAt, now));

            return episode;
        });

        if (unbound == null) {
            return;
        }

        if (unbound.getPublishStatus() == EpisodePublishStatus.PUBLISHED) {
            episodeCacheHelper.evictByAnime(unbound.getAnimeId(), List.of(episodeId), false);
        }

        log.info("管理端解绑分集当前生效视频完成: operatorId={}, episodeId={}, videoId={}",
                AuthContext.currentAccountId(), episodeId, unbound.getActiveVideoId());
    }

    /**
     * 立即废弃指定的非生效、非转码中视频版本，并在同一事务内写入 Outbox 通知文件服务清理原片与 HLS 目录
     *
     * @param episodeId 分集 ID
     * @param videoId   视频版本 ID
     */
    @Override
    public void deleteVideo(Long episodeId, Long videoId) {
        transactionTemplate.executeWithoutResult(status -> {
            Episode episode = episodeMapper.selectActiveByIdForUpdate(episodeId);
            if (episode == null) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }
            if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                    .eq(Anime::getId, episode.getAnimeId())
                    .isNull(Anime::getDeletedAt))) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }

            EpisodeVideo episodeVideo = episodeVideoMapper.selectOne(new LambdaQueryWrapper<EpisodeVideo>()
                    .select(EpisodeVideo::getId, EpisodeVideo::getSourceFileId,
                            EpisodeVideo::getOutputPrefix, EpisodeVideo::getStatus)
                    .eq(EpisodeVideo::getId, videoId)
                    .eq(EpisodeVideo::getEpisodeId, episodeId)
                    .isNull(EpisodeVideo::getDeletedAt));
            if (episodeVideo == null) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_NOT_FOUND);
            }

            if (videoId.equals(episode.getActiveVideoId())
                    || episodeVideo.getStatus() == EpisodeVideoStatus.PROCESSING) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_DELETE_FORBIDDEN);
            }

            OffsetDateTime now = TimeUtils.utcNow();
            int updated = episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                    .eq(EpisodeVideo::getId, videoId)
                    .eq(EpisodeVideo::getEpisodeId, episodeId)
                    .ne(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                    .isNull(EpisodeVideo::getDeletedAt)
                    .set(EpisodeVideo::getDeletedAt, now)
                    .set(EpisodeVideo::getUpdatedAt, now));
            if (updated == 0) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_DELETE_FORBIDDEN);
            }

            // 单个私有原片与分集视频版本严格一对一，废弃后可直接纳入清理
            List<Long> deletableFileIds = episodeVideo.getSourceFileId() != null
                    ? List.of(episodeVideo.getSourceFileId())
                    : List.of();

            List<String> prefixes = episodeVideo.getOutputPrefix() != null
                    ? List.of(episodeVideo.getOutputPrefix())
                    : List.of();
            episodeVideoOutboxHelper.publishMediaCleanupRequested(deletableFileIds, prefixes);
        });

        log.info("管理端废弃分集视频版本并写入清理 Outbox 完成: operatorId={}, episodeId={}, videoId={}",
                AuthContext.currentAccountId(), episodeId, videoId);
    }

    @Override
    public void retireVideosByEpisodeIds(Collection<Long> episodeIds, OffsetDateTime retiredAt) {
        if (episodeIds == null || episodeIds.isEmpty()) {
            return;
        }

        episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                .in(EpisodeVideo::getEpisodeId, episodeIds)
                .isNull(EpisodeVideo::getDeletedAt)
                .isNull(EpisodeVideo::getReplacedAt)
                .set(EpisodeVideo::getReplacedAt, retiredAt)
                .set(EpisodeVideo::getUpdatedAt, retiredAt));
    }

    private void requireActiveEpisode(Long episodeId) {
        Episode episode = episodeMapper.selectOne(new LambdaQueryWrapper<Episode>()
                .select(Episode::getId, Episode::getAnimeId)
                .eq(Episode::getId, episodeId)
                .isNull(Episode::getDeletedAt));
        if (episode == null) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }
        if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, episode.getAnimeId())
                .isNull(Anime::getDeletedAt))) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }
    }
}
