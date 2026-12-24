package com.nep.yozora.anime.episode.task;

import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.common.config.properties.AnimeVideoProperties;
import com.nep.yozora.anime.episode.constants.EpisodeRedisConstants;
import com.nep.yozora.anime.episode.mapper.EpisodeVideoMapper;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;
import com.nep.yozora.anime.episode.support.EpisodeVideoOutboxHelper;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.redis.helper.DistributedLockHelper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 分集视频转码超时兜底与冷却期延迟回收任务
 * 废弃视频在同一事务内逻辑锁定并写入 Outbox 通知文件服务清理原片与公开桶 HLS 目录
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "yozora.anime.video.cleanup", name = "enabled", havingValue = "true")
public class EpisodeVideoCleanupTask {
    private final EpisodeVideoMapper episodeVideoMapper;
    private final EpisodeVideoOutboxHelper episodeVideoOutboxHelper;
    private final DistributedLockHelper distributedLockHelper;
    private final TransactionTemplate transactionTemplate;
    private final AnimeVideoProperties animeVideoProperties;

    @Scheduled(cron = "${yozora.anime.video.cleanup.cron}")
    public void cleanup() {
        distributedLockHelper.tryRun(EpisodeRedisConstants.VIDEO_CLEANUP_LOCK_KEY, this::executeCleanup);
    }

    private void executeCleanup() {
        OffsetDateTime now = TimeUtils.utcNow();
        AnimeVideoProperties.Cleanup cleanup = animeVideoProperties.cleanup();

        // 1. 极端兜底：将长时间未收到终态回调的 PROCESSING 记录收敛为 FAILED，解除分集转码阻塞
        OffsetDateTime processingDeadline = now.minus(cleanup.processingTimeout());
        int timedOutCount = episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                .isNull(EpisodeVideo::getDeletedAt)
                .lt(EpisodeVideo::getUpdatedAt, processingDeadline)
                .set(EpisodeVideo::getStatus, EpisodeVideoStatus.FAILED)
                .set(EpisodeVideo::getErrorMessage, "转码任务超时未响应")
                .set(EpisodeVideo::getFinishedAt, now)
                .set(EpisodeVideo::getUpdatedAt, now));

        // 2. 同事务原子锁定已过冷却期/失败保留期的视频记录并写入媒体清理 Outbox 事件
        OffsetDateTime replaceDeadline = now.minus(cleanup.replaceGracePeriod());
        OffsetDateTime failedDeadline = now.minus(cleanup.failedRetentionPeriod());

        Integer lockedCount = transactionTemplate.execute(status -> {
            List<EpisodeVideo> lockedVideos = episodeVideoMapper.lockExpiredVideosForCleanup(
                    replaceDeadline, failedDeadline, now, cleanup.batchSize());
            if (lockedVideos == null || lockedVideos.isEmpty()) {
                return 0;
            }

            Set<Long> candidateFileIds = new LinkedHashSet<>();
            Set<String> prefixes = new LinkedHashSet<>();
            for (EpisodeVideo video : lockedVideos) {
                if (video.getSourceFileId() != null) {
                    candidateFileIds.add(video.getSourceFileId());
                }
                if (StringUtils.hasText(video.getOutputPrefix())) {
                    prefixes.add(video.getOutputPrefix());
                }
            }

            // 仅通知清理无任何未删视频版本复用的私有原片
            List<Long> deletableFileIds = List.of();
            if (!candidateFileIds.isEmpty()) {
                Set<Long> activeReferencedFileIds = episodeVideoMapper.selectList(
                        new LambdaQueryWrapper<EpisodeVideo>()
                                .select(EpisodeVideo::getSourceFileId)
                                .isNull(EpisodeVideo::getDeletedAt)
                                .in(EpisodeVideo::getSourceFileId, candidateFileIds))
                        .stream()
                        .map(EpisodeVideo::getSourceFileId)
                        .collect(Collectors.toSet());
                deletableFileIds = candidateFileIds.stream()
                        .filter(fileId -> !activeReferencedFileIds.contains(fileId))
                        .toList();
            }

            episodeVideoOutboxHelper.publishMediaCleanupRequested(deletableFileIds, prefixes);
            return lockedVideos.size();
        });

        int cleaned = lockedCount != null ? lockedCount : 0;
        if (timedOutCount > 0 || cleaned > 0) {
            log.info("分集视频超时收敛与冷却期回收完成: timedOutCount={}, lockedAndQueuedCount={}",
                    timedOutCount, cleaned);
        }
    }
}
