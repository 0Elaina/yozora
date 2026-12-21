package com.nep.yozora.anime.episode.task;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.common.config.properties.AnimeVideoProperties;
import com.nep.yozora.anime.episode.constants.EpisodeRedisConstants;
import com.nep.yozora.anime.episode.mapper.EpisodeVideoMapper;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.common.redis.helper.DistributedLockHelper;
import com.nep.yozora.file.api.client.FileInternalClient;
import com.nep.yozora.file.api.client.FileJobInternalClient;
import com.nep.yozora.file.api.model.dto.FileBatchDeleteRequest;
import com.nep.yozora.file.api.model.dto.FileJobBatchDeleteRequest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 分集视频冷却期延迟回收任务
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "yozora.anime.video.cleanup", name = "enabled", havingValue = "true")
public class EpisodeVideoCleanupTask {
    private final EpisodeVideoMapper episodeVideoMapper;
    private final FileJobInternalClient fileJobInternalClient;
    private final FileInternalClient fileInternalClient;
    private final DistributedLockHelper distributedLockHelper;
    private final AnimeVideoProperties animeVideoProperties;

    /**
     * 定时执行废弃分集视频锁定与下游资产批量回收
     */
    @Scheduled(cron = "${yozora.anime.video.cleanup.cron}")
    public void cleanup() {
        distributedLockHelper.tryRun(EpisodeRedisConstants.VIDEO_CLEANUP_LOCK_KEY, this::executeCleanup);
    }

    private void executeCleanup() {
        // 统一使用本轮调度启动的 UTC 时间作为截止线计算与状态回写的时间戳基准
        OffsetDateTime now = TimeUtils.utcNow();
        AnimeVideoProperties.Cleanup cleanup = animeVideoProperties.cleanup();

        // 计算被替换旧版本的冷却截止线与失败记录的保留截止线
        OffsetDateTime replaceDeadline = now.minus(cleanup.replaceGracePeriod());
        OffsetDateTime failedDeadline = now.minus(cleanup.failedRetentionPeriod());

        // 原子逻辑锁定已过冷却期的淘汰版本，写入 deletedAt 后即可进入待回收队列
        int lockedReplaced = episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                .isNull(EpisodeVideo::getDeletedAt)
                .isNotNull(EpisodeVideo::getReplacedAt)
                .lt(EpisodeVideo::getReplacedAt, replaceDeadline)
                .set(EpisodeVideo::getDeletedAt, now)
                .set(EpisodeVideo::getUpdatedAt, now));

        // 原子逻辑锁定超过保留期的失败记录，释放历史无效记录及其关联的下游存储资源
        int lockedFailed = episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                .isNull(EpisodeVideo::getDeletedAt)
                .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.FAILED)
                .lt(EpisodeVideo::getFinishedAt, failedDeadline)
                .set(EpisodeVideo::getDeletedAt, now)
                .set(EpisodeVideo::getUpdatedAt, now));

        // 按逻辑删除时间升序分批捞取已锁定但尚未通知下游清理的记录，优先回收最早废弃的数据
        LambdaQueryWrapper<EpisodeVideo> pendingWrapper = new LambdaQueryWrapper<EpisodeVideo>()
                .select(EpisodeVideo::getId, EpisodeVideo::getJobId, EpisodeVideo::getSourceFileId)
                .isNotNull(EpisodeVideo::getDeletedAt)
                .isNull(EpisodeVideo::getCleanedAt)
                .orderByAsc(EpisodeVideo::getDeletedAt);
        List<EpisodeVideo> pendingVideos = PageUtils.selectLimit(episodeVideoMapper, pendingWrapper,
                cleanup.batchSize());

        int cleanedCount = 0;
        if (!pendingVideos.isEmpty()) {
            // 拆分收集待回写的主键列表、待删转码任务 ID 集合与候选原片文件 ID 集合，使用 LinkedHashSet 去重并保序
            List<Long> pendingIds = new ArrayList<>(pendingVideos.size());
            Set<Long> jobIds = new LinkedHashSet<>();
            Set<Long> candidateFileIds = new LinkedHashSet<>();

            for (EpisodeVideo video : pendingVideos) {
                pendingIds.add(video.getId());
                if (video.getJobId() != null) {
                    jobIds.add(video.getJobId());
                }
                if (video.getSourceFileId() != null) {
                    candidateFileIds.add(video.getSourceFileId());
                }
            }

            // 反查候选原片是否仍被任意未逻辑删除的视频版本引用，排除复用中的源文件以防误删线上资产
            List<Long> deletableFileIds = List.of();
            if (!candidateFileIds.isEmpty()) {
                Set<Long> activeReferencedFileIds = episodeVideoMapper.selectList(new LambdaQueryWrapper<EpisodeVideo>()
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

            // 批量通知文件服务逻辑删除转码任务产物与无引用原片
            // 下游两个批量删除接口均幂等，全部调用成功后才回写 cleanedAt，任一调用失败则保留现场留待下轮整体重试
            try {
                if (!jobIds.isEmpty()) {
                    fileJobInternalClient.batchDeleteJobs(new FileJobBatchDeleteRequest(List.copyOf(jobIds)));
                }
                if (!deletableFileIds.isEmpty()) {
                    fileInternalClient.batchDeleteFiles(new FileBatchDeleteRequest(deletableFileIds));
                }
                cleanedCount = episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                        .in(EpisodeVideo::getId, pendingIds)
                        .isNotNull(EpisodeVideo::getDeletedAt)
                        .isNull(EpisodeVideo::getCleanedAt)
                        .set(EpisodeVideo::getCleanedAt, now)
                        .set(EpisodeVideo::getUpdatedAt, now));
            } catch (RuntimeException ex) {
                log.warn("批量通知文件服务清理废弃分集视频失败，等待下轮重试: count={}, jobCount={}, fileCount={}",
                        pendingVideos.size(), jobIds.size(), deletableFileIds.size(), ex);
            }
        }

        if (lockedReplaced > 0 || lockedFailed > 0 || cleanedCount > 0) {
            log.info("分集视频冷却期清理完成: lockedReplacedCount={}, lockedFailedCount={}, cleanedCount={}",
                    lockedReplaced, lockedFailed, cleanedCount);
        }
    }
}