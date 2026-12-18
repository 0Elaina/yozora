package com.nep.yozora.anime.episode.service.impl;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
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
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.client.FileJobInternalClient;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.CreateFileJobRequest;
import com.nep.yozora.file.api.model.dto.FileJobDTO;
import com.nep.yozora.file.api.model.enums.FileJobType;

import feign.FeignException;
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
    private final FileJobInternalClient fileJobInternalClient;
    private final TransactionTemplate transactionTemplate;

    /**
     * 为分集绑定视频并创建 HLS 转码任务
     *
     * @param episodeId 分集 ID
     * @param request   绑定视频请求参数
     * @return 视频绑定结果，包含视频版本 ID 与转码任务 ID
     */
    @Override
    public BindEpisodeVideoVO bindVideo(Long episodeId, BindEpisodeVideoRequest request) {
        // 校验分集与所属番剧存在且未删除
        Episode episode = episodeMapper.selectOne(new LambdaQueryWrapper<Episode>()
                .select(Episode::getId, Episode::getAnimeId, Episode::getActiveVideoId, Episode::getPublishStatus)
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

        // 前置校验当前分集不存在进行中的转码任务
        if (episodeVideoMapper.exists(new LambdaQueryWrapper<EpisodeVideo>()
                .eq(EpisodeVideo::getEpisodeId, episodeId)
                .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                .isNull(EpisodeVideo::getDeletedAt))) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
        }

        // 事务外调用文件服务创建 HLS 转码任务
        ApiResponse<FileJobDTO> response;
        try {
            response = fileJobInternalClient.createJob(
                    new CreateFileJobRequest(request.sourceFileId(), FileJobType.VIDEO_HLS, null));
        } catch (BusinessException ex) {
            // 将下游文件服务错误码映射为分集业务错误码
            String code = ex.getApiCode().code();
            if (FileApiCode.FILE_NOT_FOUND.code().equals(code)
                    || FileApiCode.FILE_INVALID_STATUS.code().equals(code)) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_FILE_INVALID);
            }
            if (FileApiCode.FILE_JOB_ALREADY_RUNNING.code().equals(code)) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
            }
            throw ex;
        } catch (FeignException ex) {
            throw new BusinessException(ApiCode.SERVICE_UNAVAILABLE, "文件处理服务暂不可用，请稍后重试", ex);
        }

        // 校验远程任务响应结果
        FileJobDTO job = response != null ? response.data() : null;
        if (job == null || job.id() == null) {
            throw new BusinessException(ApiCode.SERVICE_UNAVAILABLE, "文件处理服务返回异常");
        }

        // 组装并保存分集视频记录
        EpisodeVideo episodeVideo = new EpisodeVideo();
        episodeVideo.setEpisodeId(episodeId);
        episodeVideo.setJobId(job.id());
        episodeVideo.setSourceFileId(request.sourceFileId());
        episodeVideo.setStatus(EpisodeVideoStatus.PROCESSING);
        episodeVideo.setVariants(List.of());

        try {
            episodeVideoMapper.insert(episodeVideo);
        } catch (DuplicateKeyException ex) {
            // 并发冲突时静默补偿删除多余转码任务
            try {
                fileJobInternalClient.deleteJob(job.id());
            } catch (Exception cleanupEx) {
                log.warn("并发冲突回滚删除多余转码任务失败: episodeId={}, jobId={}", episodeId, job.id(), cleanupEx);
            }
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
        }

        log.info("管理端绑定分集视频并创建转码任务成功: operatorId={}, episodeId={}, videoId={}, jobId={}, sourceFileId={}",
                AuthContext.currentAccountId(), episodeId, episodeVideo.getId(), job.id(), request.sourceFileId());
        return BindEpisodeVideoVO.builder()
                .videoId(String.valueOf(episodeVideo.getId()))
                .jobId(String.valueOf(job.id()))
                .build();
    }

    /**
     * 重试失败状态的分集视频转码任务
     *
     * @param episodeId 分集 ID
     * @param videoId   视频版本 ID
     */
    @Override
    public void retryVideo(Long episodeId, Long videoId) {
        // 校验分集与所属番剧存在且未删除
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

        // 校验目标视频记录存在且处于失败状态
        EpisodeVideo episodeVideo = episodeVideoMapper.selectOne(new LambdaQueryWrapper<EpisodeVideo>()
                .select(EpisodeVideo::getId, EpisodeVideo::getJobId, EpisodeVideo::getStatus)
                .eq(EpisodeVideo::getId, videoId)
                .eq(EpisodeVideo::getEpisodeId, episodeId)
                .isNull(EpisodeVideo::getDeletedAt));
        if (episodeVideo == null) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_NOT_FOUND);
        }
        if (episodeVideo.getStatus() != EpisodeVideoStatus.FAILED) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_STATUS_INVALID);
        }

        // 前置校验同分集不存在其他进行中的转码任务
        if (episodeVideoMapper.exists(new LambdaQueryWrapper<EpisodeVideo>()
                .eq(EpisodeVideo::getEpisodeId, episodeId)
                .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                .ne(EpisodeVideo::getId, episodeVideo.getId())
                .isNull(EpisodeVideo::getDeletedAt))) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
        }

        // 事务外调用文件服务重试对应转码任务
        try {
            fileJobInternalClient.retryJob(episodeVideo.getJobId());
        } catch (BusinessException ex) {
            // 将下游文件服务错误码映射为分集业务错误码
            String code = ex.getApiCode().code();
            if (FileApiCode.FILE_NOT_FOUND.code().equals(code)
                    || FileApiCode.FILE_INVALID_STATUS.code().equals(code)) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_FILE_INVALID);
            }
            if (FileApiCode.FILE_JOB_ALREADY_RUNNING.code().equals(code)) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
            }
            if (FileApiCode.FILE_JOB_INVALID_STATUS.code().equals(code)) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_STATUS_INVALID);
            }
            if (FileApiCode.FILE_JOB_NOT_FOUND.code().equals(code)) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_NOT_FOUND);
            }
            throw ex;
        } catch (FeignException ex) {
            throw new BusinessException(ApiCode.SERVICE_UNAVAILABLE, "文件处理服务暂不可用，请稍后重试", ex);
        }

        // 远程重试成功后按条件将本地记录重置为转码中
        try {
            int updated = episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                    .eq(EpisodeVideo::getId, videoId)
                    .eq(EpisodeVideo::getEpisodeId, episodeId)
                    .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.FAILED)
                    .isNull(EpisodeVideo::getDeletedAt)
                    .set(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                    .set(EpisodeVideo::getErrorMessage, null)
                    .set(EpisodeVideo::getFinishedAt, null)
                    .set(EpisodeVideo::getUpdatedAt, TimeUtils.utcNow()));
            if (updated == 0) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_STATUS_INVALID);
            }
        } catch (DuplicateKeyException ex) {
            // 并发冲突时提示已有进行中的转码任务
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
        }

        log.info("管理端重试分集视频转码任务成功: operatorId={}, episodeId={}, videoId={}, jobId={}",
                AuthContext.currentAccountId(), episodeId, videoId, episodeVideo.getJobId());
    }

    /**
     * 将冷却期内未删除且已就绪的视频版本切换为分集当前生效视频
     *
     * @param episodeId 分集 ID
     * @param videoId   目标视频版本 ID
     */
    @Override
    public void activateVideo(Long episodeId, Long videoId) {
        // 事务内行锁分集并校验视频状态，避免 READ COMMITTED 并发换源丢失更新
        Episode switched = transactionTemplate.execute(status -> {
            // 加行锁查询分集并校验所属番剧未删除
            Episode episode = episodeMapper.selectActiveByIdForUpdate(episodeId);
            if (episode == null) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }
            if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                    .eq(Anime::getId, episode.getAnimeId())
                    .isNull(Anime::getDeletedAt))) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }

            // 校验目标视频存在且处于就绪状态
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
            // 目标视频已是当前生效源时幂等返回
            if (videoId.equals(episode.getActiveVideoId())) {
                return null;
            }

            OffsetDateTime now = TimeUtils.utcNow();

            // 条件移出冷却期，防止与定时 GC 并发锁定产生竞态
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

            // 原生效视频进入冷却期等待延迟回收
            if (episode.getActiveVideoId() != null) {
                episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                        .eq(EpisodeVideo::getId, episode.getActiveVideoId())
                        .isNull(EpisodeVideo::getDeletedAt)
                        .set(EpisodeVideo::getReplacedAt, now)
                        .set(EpisodeVideo::getUpdatedAt, now));
            }

            // 原子切换分集生效视频指针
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

        // 事务提交后再清理已上架分集的公开列表、详情与播放缓存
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
        // 事务内行锁分集后完成解绑与原生效视频冷却标记
        Episode unbound = transactionTemplate.execute(status -> {
            // 加行锁查询分集并校验所属番剧未删除
            Episode episode = episodeMapper.selectActiveByIdForUpdate(episodeId);
            if (episode == null) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }
            if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                    .eq(Anime::getId, episode.getAnimeId())
                    .isNull(Anime::getDeletedAt))) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }
            // 当前无生效视频时幂等返回
            if (episode.getActiveVideoId() == null) {
                return null;
            }

            OffsetDateTime now = TimeUtils.utcNow();

            // 清空分集当前生效视频指针
            episodeMapper.update(null, new LambdaUpdateWrapper<Episode>()
                    .eq(Episode::getId, episodeId)
                    .isNull(Episode::getDeletedAt)
                    .set(Episode::getActiveVideoId, null)
                    .set(Episode::getUpdatedAt, now));

            // 原生效视频进入冷却期等待延迟回收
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

        // 事务提交后再清理已上架分集的公开列表、详情与播放缓存
        if (unbound.getPublishStatus() == EpisodePublishStatus.PUBLISHED) {
            episodeCacheHelper.evictByAnime(unbound.getAnimeId(), List.of(episodeId), false);
        }

        log.info("管理端解绑分集当前生效视频完成: operatorId={}, episodeId={}, videoId={}",
                AuthContext.currentAccountId(), episodeId, unbound.getActiveVideoId());
    }

    /**
     * 立即废弃指定的非生效、非转码中视频版本（跳过冷却期进入下轮 GC 回收）
     *
     * @param episodeId 分集 ID
     * @param videoId   视频版本 ID
     */
    @Override
    public void deleteVideo(Long episodeId, Long videoId) {
        // 本地事务内行锁分集后校验归属与状态并执行逻辑删除，避免与激活切换并发竞态
        transactionTemplate.executeWithoutResult(status -> {
            // 加行锁查询分集并校验所属番剧未删除
            Episode episode = episodeMapper.selectActiveByIdForUpdate(episodeId);
            if (episode == null) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }
            if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                    .eq(Anime::getId, episode.getAnimeId())
                    .isNull(Anime::getDeletedAt))) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }

            // 校验目标视频存在且归属当前分集
            EpisodeVideo episodeVideo = episodeVideoMapper.selectOne(new LambdaQueryWrapper<EpisodeVideo>()
                    .select(EpisodeVideo::getId, EpisodeVideo::getStatus)
                    .eq(EpisodeVideo::getId, videoId)
                    .eq(EpisodeVideo::getEpisodeId, episodeId)
                    .isNull(EpisodeVideo::getDeletedAt));
            if (episodeVideo == null) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_NOT_FOUND);
            }

            // 当前生效或转码中的视频不可直接废弃
            if (videoId.equals(episode.getActiveVideoId())
                    || episodeVideo.getStatus() == EpisodeVideoStatus.PROCESSING) {
                throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_DELETE_FORBIDDEN);
            }

            OffsetDateTime now = TimeUtils.utcNow();

            // 条件逻辑删除，直接锁定供定时 GC 通知下游清理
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
        });

        log.info("管理端废弃分集视频版本完成: operatorId={}, episodeId={}, videoId={}",
                AuthContext.currentAccountId(), episodeId, videoId);
    }

    /**
     * 按分集 ID 集合批量淘汰关联视频记录并写入冷却期起点
     * 仅补充尚未标记淘汰的未删记录，保留已有更早的冷却时间
     *
     * @param episodeIds 分集 ID 集合
     * @param retiredAt  淘汰时间
     */
    @Override
    public void retireVideosByEpisodeIds(Collection<Long> episodeIds, OffsetDateTime retiredAt) {
        if (episodeIds == null || episodeIds.isEmpty()) {
            return;
        }

        // 批量将未删除且尚未进入冷却期的视频标记为已淘汰
        episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                .in(EpisodeVideo::getEpisodeId, episodeIds)
                .isNull(EpisodeVideo::getDeletedAt)
                .isNull(EpisodeVideo::getReplacedAt)
                .set(EpisodeVideo::getReplacedAt, retiredAt)
                .set(EpisodeVideo::getUpdatedAt, retiredAt));
    }
}
