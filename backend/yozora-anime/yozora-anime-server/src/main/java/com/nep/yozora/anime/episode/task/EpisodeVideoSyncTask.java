package com.nep.yozora.anime.episode.task;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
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
import com.nep.yozora.anime.episode.service.EpisodeVideoSyncService;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.common.redis.helper.DistributedLockHelper;
import com.nep.yozora.file.api.client.FileJobInternalClient;
import com.nep.yozora.file.api.model.dto.FileJobBatchQueryRequest;
import com.nep.yozora.file.api.model.dto.FileJobDTO;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;
import com.nep.yozora.file.api.model.event.FileJobFinishedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "yozora.anime.video.sync", name = "enabled", havingValue = "true")
public class EpisodeVideoSyncTask {
    private final EpisodeVideoMapper episodeVideoMapper;
    private final EpisodeVideoSyncService episodeVideoSyncService;
    private final FileJobInternalClient fileJobInternalClient;
    private final DistributedLockHelper distributedLockHelper;
    private final AnimeVideoProperties animeVideoProperties;

    /**
     * 定时批量对账滞留的转码中分集视频
     */
    @Scheduled(cron = "${yozora.anime.video.sync.cron}")
    public void syncStaleProcessingVideos() {
        distributedLockHelper.tryRun(EpisodeRedisConstants.VIDEO_SYNC_LOCK_KEY, this::executeSync);
    }

    private void executeSync() {
        // 统一使用本轮调度启动的 UTC 时间作为截止线计算与回写时间戳基准
        OffsetDateTime now = TimeUtils.utcNow();
        AnimeVideoProperties.Sync sync = animeVideoProperties.sync();

        // 计算滞留对账截止时间，筛选长时间停留在 PROCESSING 且未逻辑删除的记录
        // 按更新时间升序分批捞取，优先对账滞留最久的转码任务
        OffsetDateTime syncDeadline = now.minus(sync.processingSyncTimeout());
        LambdaQueryWrapper<EpisodeVideo> wrapper = new LambdaQueryWrapper<EpisodeVideo>()
                .select(EpisodeVideo::getId, EpisodeVideo::getJobId, EpisodeVideo::getSourceFileId)
                .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                .isNull(EpisodeVideo::getDeletedAt)
                .lt(EpisodeVideo::getUpdatedAt, syncDeadline)
                .orderByAsc(EpisodeVideo::getUpdatedAt);
        List<EpisodeVideo> staleVideos = PageUtils.selectLimit(episodeVideoMapper, wrapper, sync.batchSize());
        if (staleVideos.isEmpty()) {
            return;
        }

        // 提取去重后的任务 ID，通过单次批量接口向文件服务拉取权威状态以减少远程调用开销
        // 批量查询失败时直接结束本轮调度，保留现场等待下轮重试
        List<Long> jobIds = staleVideos.stream().map(EpisodeVideo::getJobId).distinct().toList();
        Map<Long, FileJobDTO> jobMap;
        try {
            ApiResponse<List<FileJobDTO>> response = fileJobInternalClient
                    .batchGetJobs(new FileJobBatchQueryRequest(jobIds));
            List<FileJobDTO> jobs = response != null && response.data() != null ? response.data() : List.of();
            jobMap = jobs.stream()
                    .collect(Collectors.toMap(FileJobDTO::id, Function.identity()));
        } catch (RuntimeException ex) {
            log.warn("批量对账查询文件处理任务失败，等待下轮重试: count={}", jobIds.size(), ex);
            return;
        }

        // 在内存中拆分为仍在进行中的记录 ID 与已进入终态的事件列表
        // 下游任务缺失的记录同样构造失败终态事件，统一交由批量同步服务收敛解卡
        List<Long> stillRunningIds = new ArrayList<>();
        List<FileJobFinishedEvent> terminalEvents = new ArrayList<>();

        for (EpisodeVideo video : staleVideos) {
            FileJobDTO job = jobMap.get(video.getJobId());
            if (job == null) {
                // 下游未返回对应任务，构造失败完成事件以解除分集永久阻塞
                terminalEvents.add(FileJobFinishedEvent.builder()
                        .jobId(video.getJobId())
                        .jobType(FileJobType.VIDEO_HLS)
                        .sourceFileId(video.getSourceFileId())
                        .status(FileJobStatus.FAILED)
                        .result(null)
                        .errorMessage("下游文件处理任务不存在")
                        .finishedAt(now)
                        .build());
                continue;
            }
            if (job.status() != null && job.status().isTerminal()) {
                // 下游已进入终态，转换为标准完成事件等待批量收敛
                terminalEvents.add(FileJobFinishedEvent.of(job));
            } else {
                // 下游仍在转码中，暂存 ID 等待批量推迟更新时间
                stillRunningIds.add(video.getId());
            }
        }

        // 单条 SQL 批量刷新仍在进行中记录的更新时间作为冷却窗口，避免下一周期重复捞取打压文件服务
        // 附带状态与未删除条件防止覆盖并发回调刚刚写入的终态记录
        if (!stillRunningIds.isEmpty()) {
            episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                    .in(EpisodeVideo::getId, stillRunningIds)
                    .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                    .isNull(EpisodeVideo::getDeletedAt)
                    .set(EpisodeVideo::getUpdatedAt, now));
        }

        // 单次批量调用同步服务完成所有终态记录的批量 DB 收敛与关联缓存清理
        int syncedCount = terminalEvents.isEmpty() ? 0 : episodeVideoSyncService.syncJobResults(terminalEvents);

        log.info("分集视频滞留转码批量对账完成: scannedCount={}, stillRunningCount={}, syncedCount={}",
                staleVideos.size(), stillRunningIds.size(), syncedCount);
    }
}