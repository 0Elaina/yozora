package com.nep.yozora.anime.episode.service.impl;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.EpisodeVideoMapper;
import com.nep.yozora.anime.episode.mapper.model.EpisodeVideoFailUpdate;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;
import com.nep.yozora.anime.episode.service.EpisodeVideoSyncService;
import com.nep.yozora.anime.episode.support.EpisodeCacheHelper;
import com.nep.yozora.common.core.utils.NumberUtils;
import com.nep.yozora.common.core.utils.StrUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;
import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;
import com.nep.yozora.file.api.model.event.FileJobFinishedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 分集视频转码结果同步服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EpisodeVideoSyncServiceImpl implements EpisodeVideoSyncService {
    private final EpisodeVideoMapper episodeVideoMapper;
    private final EpisodeMapper episodeMapper;
    private final AnimeMapper animeMapper;
    private final EpisodeCacheHelper episodeCacheHelper;
    private final TransactionTemplate transactionTemplate;

    /**
     * 同步单条文件处理任务终态事件，直接复用批量同步入口
     *
     * @param event 文件处理任务终态事件
     */
    @Override
    public void syncJobResult(FileJobFinishedEvent event) {
        if (event == null) {
            log.warn("忽略空的文件处理终态事件");
            return;
        }
        syncJobResults(List.of(event));
    }

    /**
     * 批量同步视频 HLS 转码终态结果
     * 失败终态单条 SQL 批量回写；成功终态按分集独立行锁事务完成产物落库、旧源冷却与生效指针切换，事务后统一清理缓存
     *
     * @param events 文件处理任务终态事件集合
     * @return 实际完成状态推进的记录条数
     */
    @Override
    public int syncJobResults(Collection<FileJobFinishedEvent> events) {
        if (events == null || events.isEmpty()) {
            return 0;
        }

        // 过滤非法或非视频 HLS 终态事件，并按 jobId 去重
        Map<Long, FileJobFinishedEvent> validEventsByJobId = new LinkedHashMap<>();
        for (FileJobFinishedEvent event : events) {
            if (event == null
                    || !NumberUtils.isPositive(event.jobId())
                    || event.jobType() != FileJobType.VIDEO_HLS
                    || event.status() == null
                    || !event.status().isTerminal()) {
                log.warn("忽略非法或非视频 HLS 终态事件: event={}", event);
                continue;
            }
            validEventsByJobId.put(event.jobId(), event);
        }
        if (validEventsByJobId.isEmpty()) {
            return 0;
        }

        // 批量定位未删除且尚未就绪的本地分集视频记录
        List<EpisodeVideo> matchedVideos = episodeVideoMapper.selectList(new LambdaQueryWrapper<EpisodeVideo>()
                .select(EpisodeVideo::getId, EpisodeVideo::getEpisodeId, EpisodeVideo::getJobId)
                .in(EpisodeVideo::getJobId, validEventsByJobId.keySet())
                .isNull(EpisodeVideo::getDeletedAt)
                .ne(EpisodeVideo::getStatus, EpisodeVideoStatus.READY));
        if (matchedVideos.isEmpty()) {
            return 0;
        }

        OffsetDateTime now = TimeUtils.utcNow();
        List<EpisodeVideoFailUpdate> failUpdates = new ArrayList<>();
        Set<Long> publishedAnimeIds = new LinkedHashSet<>();
        Set<Long> publishedEpisodeIds = new LinkedHashSet<>();
        int readyCount = 0;

        for (EpisodeVideo video : matchedVideos) {
            FileJobFinishedEvent event = validEventsByJobId.get(video.getJobId());
            OffsetDateTime finishedAt = event.finishedAt() != null ? event.finishedAt() : now;
            VideoHlsResultDTO hls = event.result() instanceof VideoHlsResultDTO dto ? dto : null;

            // 失败或缺失有效 HLS 清单的记录归入失败批，稍后单条 SQL 批量回写
            if (event.status() != FileJobStatus.SUCCEEDED
                    || hls == null
                    || !StringUtils.hasText(hls.masterPlaylistKey())) {
                String message;
                if (event.status() == FileJobStatus.SUCCEEDED) {
                    message = "转码产物缺少有效的 HLS 主清单路径";
                } else {
                    String limited = StrUtils.limit(event.errorMessage(), 1000);
                    message = limited != null ? limited : "视频转码失败";
                }
                failUpdates.add(new EpisodeVideoFailUpdate(video.getId(), message, finishedAt));
                continue;
            }

            // 成功记录按分集行锁独立事务切换生效指针，避免跨分集多行锁与复杂 JSONB 批量拼接
            Episode activated = transactionTemplate.execute(status -> {
                Episode ep = episodeMapper.selectActiveByIdForUpdate(video.getEpisodeId());
                boolean epActive = ep != null && animeMapper.exists(new LambdaQueryWrapper<Anime>()
                        .eq(Anime::getId, ep.getAnimeId())
                        .isNull(Anime::getDeletedAt));

                int updated = episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                        .eq(EpisodeVideo::getId, video.getId())
                        .isNull(EpisodeVideo::getDeletedAt)
                        .ne(EpisodeVideo::getStatus, EpisodeVideoStatus.READY)
                        .set(EpisodeVideo::getStatus, EpisodeVideoStatus.READY)
                        .set(EpisodeVideo::getDurationSeconds, hls.durationSeconds())
                        .set(EpisodeVideo::getSourceWidth, hls.sourceWidth())
                        .set(EpisodeVideo::getSourceHeight, hls.sourceHeight())
                        .set(EpisodeVideo::getMasterPlaylistKey, hls.masterPlaylistKey())
                        .set(EpisodeVideo::getVariants, hls.variants(), PgJsonbTypeHandler.MAPPING)
                        .set(EpisodeVideo::getErrorMessage, null)
                        .set(EpisodeVideo::getFinishedAt, finishedAt)
                        .set(EpisodeVideo::getReplacedAt, epActive ? null : now)
                        .set(EpisodeVideo::getUpdatedAt, now));
                if (updated == 0 || !epActive) {
                    return null;
                }

                // 原生效视频进入冷却期等待延迟回收
                if (ep.getActiveVideoId() != null && !ep.getActiveVideoId().equals(video.getId())) {
                    episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                            .eq(EpisodeVideo::getId, ep.getActiveVideoId())
                            .isNull(EpisodeVideo::getDeletedAt)
                            .set(EpisodeVideo::getReplacedAt, now)
                            .set(EpisodeVideo::getUpdatedAt, now));
                }

                // 原子切换分集生效视频指针
                episodeMapper.update(null, new LambdaUpdateWrapper<Episode>()
                        .eq(Episode::getId, ep.getId())
                        .isNull(Episode::getDeletedAt)
                        .set(Episode::getActiveVideoId, video.getId())
                        .set(Episode::getUpdatedAt, now));

                return ep;
            });

            if (activated != null) {
                readyCount++;
                if (activated.getPublishStatus() == EpisodePublishStatus.PUBLISHED) {
                    publishedAnimeIds.add(activated.getAnimeId());
                    publishedEpisodeIds.add(activated.getId());
                }
            }
        }

        // 单条 SQL 批量回写失败状态，保留原生效视频不中断播放
        int failedCount = 0;
        if (!failUpdates.isEmpty()) {
            failedCount = episodeVideoMapper.batchMarkFailed(failUpdates, now);
            log.warn("批量回写分集视频转码失败完成: requestedCount={}, updatedCount={}", failUpdates.size(), failedCount);
        }

        // 事务提交后统一批量清理受影响已上架分集的公开缓存
        if (!publishedEpisodeIds.isEmpty()) {
            episodeCacheHelper.evictByAnimes(publishedAnimeIds, publishedEpisodeIds, false);
        }

        if (readyCount > 0) {
            log.info("同步分集视频转码成功并切换生效源完成: readyCount={}, evictedPublishedEpisodeCount={}",
                    readyCount, publishedEpisodeIds.size());
        }
        return failedCount + readyCount;
    }
}
