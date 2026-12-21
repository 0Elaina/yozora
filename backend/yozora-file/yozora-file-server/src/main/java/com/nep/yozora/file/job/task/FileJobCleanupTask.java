package com.nep.yozora.file.job.task;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.common.redis.helper.DistributedLockHelper;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.event.FileJobFinishedEvent;
import com.nep.yozora.file.common.constants.FileRedisConstants;
import com.nep.yozora.file.common.storage.StorageTransferService;
import com.nep.yozora.file.config.properties.FileJobProperties;
import com.nep.yozora.file.job.constants.FileJobConstants;
import com.nep.yozora.file.job.mapper.FileProcessJobMapper;
import com.nep.yozora.file.job.model.entity.FileProcessJob;
import com.nep.yozora.file.job.support.FileJobEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "yozora.file.job.cleanup", name = "enabled", havingValue = "true")
public class FileJobCleanupTask {
    private final FileProcessJobMapper fileProcessJobMapper;
    private final StorageTransferService storageTransferService;
    private final FileJobEventPublisher fileJobEventPublisher;
    private final DistributedLockHelper distributedLockHelper;
    private final FileJobProperties fileJobProperties;

    /**
     * 定时执行文件处理任务的滞留补投、僵死回收与产物物理清理
     * 依次对长时间未被消费的待处理任务做有界冷却补投、将超时的处理中任务批量置为失败并补发终态事件、按宽限期批量删除已软删任务的存储对象
     */
    @Scheduled(cron = "${yozora.file.job.cleanup.cron}")
    public void cleanup() {
        distributedLockHelper.tryRun(FileRedisConstants.JOB_CLEANUP_LOCK_KEY, this::executeCleanup);
    }

    private void executeCleanup() {
        OffsetDateTime now = TimeUtils.utcNow();
        FileJobProperties.Cleanup cleanup = fileJobProperties.cleanup();

        // 查询超过待调度冷却阈值且未软删的 PENDING 任务，按更新时间最早优先做有界补投
        OffsetDateTime pendingDeadline = now.minus(cleanup.pendingDispatchTimeout());

        LambdaQueryWrapper<FileProcessJob> pendingWrapper = new LambdaQueryWrapper<FileProcessJob>()
                .select(FileProcessJob::getId, FileProcessJob::getJobType)
                .eq(FileProcessJob::getStatus, FileJobStatus.PENDING)
                .isNull(FileProcessJob::getDeletedAt)
                .lt(FileProcessJob::getUpdatedAt, pendingDeadline)
                .orderByAsc(FileProcessJob::getUpdatedAt);

        List<FileProcessJob> stalePendingJobs = PageUtils.selectLimit(fileProcessJobMapper, pendingWrapper,
                cleanup.batchSize());

        // 逐条补偿投递调度消息，连续失败达上限时提前熔断本轮补投
        List<Long> redispatchedIds = new ArrayList<>();
        int dispatchFailures = 0;
        for (FileProcessJob job : stalePendingJobs) {
            try {
                fileJobEventPublisher.publishDispatch(job.getJobType(), job.getId());
                redispatchedIds.add(job.getId());
                // 单次补投成功时重置连续失败计数
                dispatchFailures = 0;
            } catch (RuntimeException ex) {
                dispatchFailures++;
                log.warn("补偿投递滞留任务消息失败，等待下次调度重试: jobId={}, jobType={}", job.getId(), job.getJobType(), ex);
                if (dispatchFailures >= FileJobConstants.MAX_CLEANUP_CONSECUTIVE_FAILURES) {
                    log.warn("补偿投递滞留任务消息连续失败达到上限，提前结束本轮补投: consecutiveFailures={}, redispatchedCount={}",
                            dispatchFailures, redispatchedIds.size());
                    break;
                }
            }
        }

        // 批量刷新已补投任务的更新时间作为冷却窗口，仅更新仍处于 PENDING 且未软删的记录
        if (!redispatchedIds.isEmpty()) {
            fileProcessJobMapper.update(null, new LambdaUpdateWrapper<FileProcessJob>()
                    .in(FileProcessJob::getId, redispatchedIds)
                    .eq(FileProcessJob::getStatus, FileJobStatus.PENDING)
                    .isNull(FileProcessJob::getDeletedAt)
                    .set(FileProcessJob::getUpdatedAt, now));
        }

        // 计算僵死任务截止时间并批量将超时的处理中任务置为失败
        String staleErrorMessage = "任务执行超时或进程异常中断";
        OffsetDateTime staleDeadline = now.minus(cleanup.staleProcessingTimeout());

        List<FileProcessJob> recoveredJobs = fileProcessJobMapper.failStaleProcessingJobs(
                staleDeadline,
                staleErrorMessage,
                now,
                cleanup.batchSize());

        // 为已回收的僵死任务静默补发失败终态事件通知下游业务
        for (FileProcessJob job : recoveredJobs) {
            fileJobEventPublisher.publishFinishedQuietly(FileJobFinishedEvent.builder()
                    .jobId(job.getId())
                    .jobType(job.getJobType())
                    .sourceFileId(job.getSourceFileId())
                    .status(FileJobStatus.FAILED)
                    .result(null)
                    .errorMessage(staleErrorMessage)
                    .finishedAt(now)
                    .build());
        }

        // 查询已超过删除宽限期、尚未物理清理且非处理中的软删任务
        OffsetDateTime purgeDeadline = now.minus(cleanup.deleteGracePeriod());

        LambdaQueryWrapper<FileProcessJob> wrapper = new LambdaQueryWrapper<FileProcessJob>()
                .select(FileProcessJob::getId,
                        FileProcessJob::getOutputBucket,
                        FileProcessJob::getOutputPrefix)
                .isNotNull(FileProcessJob::getDeletedAt)
                .lt(FileProcessJob::getDeletedAt, purgeDeadline)
                .isNull(FileProcessJob::getPurgedAt)
                .ne(FileProcessJob::getStatus, FileJobStatus.PROCESSING)
                .orderByAsc(FileProcessJob::getDeletedAt);

        List<FileProcessJob> purgeableJobs = PageUtils.selectLimit(fileProcessJobMapper, wrapper, cleanup.batchSize());

        // 逐个按前缀物理删除对象存储产物，连续失败达上限时提前熔断本轮调度
        List<Long> purgedIds = new ArrayList<>();
        int consecutiveFailures = 0;
        for (FileProcessJob job : purgeableJobs) {
            try {
                storageTransferService.deleteByPrefix(job.getOutputBucket(), job.getOutputPrefix());
                purgedIds.add(job.getId());
                // 单次清理成功时重置连续失败计数
                consecutiveFailures = 0;
            } catch (RuntimeException ex) {
                consecutiveFailures++;
                log.warn("物理清理已删任务产物失败，等待下次调度重试: jobId={}, bucket={}, prefix={}", job.getId(), job.getOutputBucket(),
                        job.getOutputPrefix(), ex);
                if (consecutiveFailures >= FileJobConstants.MAX_CLEANUP_CONSECUTIVE_FAILURES) {
                    log.warn("物理清理任务产物连续失败达到上限，提前结束本轮调度: consecutiveFailures={}, purgedCount={}", consecutiveFailures,
                            purgedIds.size());
                    break;
                }
            }
        }

        // 批量回写已完成物理清理的任务标记时间
        int purgedCount = 0;
        if (!purgedIds.isEmpty()) {
            purgedCount = fileProcessJobMapper.update(null, new LambdaUpdateWrapper<FileProcessJob>()
                    .in(FileProcessJob::getId, purgedIds)
                    .isNotNull(FileProcessJob::getDeletedAt)
                    .isNull(FileProcessJob::getPurgedAt)
                    .set(FileProcessJob::getPurgedAt, now)
                    .set(FileProcessJob::getUpdatedAt, now));
        }

        // 本轮存在实际补投、回收或清理记录时输出汇总日志
        if (!redispatchedIds.isEmpty() || !recoveredJobs.isEmpty() || purgedCount > 0) {
            log.info("文件处理任务定时清理完成: redispatchedPendingCount={}, recoveredStaleCount={}, purgedOutputCount={}",
                    redispatchedIds.size(), recoveredJobs.size(), purgedCount);
        }
    }
}