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
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.event.FileJobFinishedEvent;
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
    private final FileJobProperties fileJobProperties;

    /**
     * 定时执行文件处理任务的僵死回收与产物物理清理
     * 先将超时的处理中任务批量置为失败并补发终态事件，再按宽限期批量删除已软删任务的存储对象
     */
    @Scheduled(cron = "${yozora.file.job.cleanup.cron}")
    public void cleanup() {
        OffsetDateTime now = TimeUtils.utcNow();
        FileJobProperties.Cleanup cleanup = fileJobProperties.cleanup();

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

        // 本轮存在实际回收或清理记录时输出汇总日志
        if (!recoveredJobs.isEmpty() || purgedCount > 0) {
            log.info("文件处理任务定时清理完成: recoveredStaleCount={}, purgedOutputCount={}", recoveredJobs.size(), purgedCount);
        }
    }
}