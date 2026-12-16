package com.nep.yozora.file.job.service;

import java.time.OffsetDateTime;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.model.dto.FileJobResult;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.common.storage.StorageTransferService;
import com.nep.yozora.file.job.mapper.FileProcessJobMapper;
import com.nep.yozora.file.job.model.entity.FileProcessJob;
import com.nep.yozora.file.job.support.FileJobSupport;
import com.nep.yozora.file.video.service.VideoHlsService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileJobExecutionService {
    private final FileProcessJobMapper fileProcessJobMapper;
    private final FileObjectMapper fileObjectMapper;
    private final StorageTransferService storageTransferService;
    private final VideoHlsService videoHlsService;
    private final FileJobSupport fileJobSupport;

    /**
     * 执行指定标识的文件异步处理任务
     * 通过数据库原子抢占避免重复消费，处理完成后更新终态并静默广播任务完成事件
     *
     * @param jobId 文件处理任务主键标识
     */
    public void execute(Long jobId) {
        OffsetDateTime now = TimeUtils.utcNow();

        // 原子抢占待处理任务并单次往返取回任务快照
        FileProcessJob job = fileProcessJobMapper.claimForProcessing(jobId, now);
        if (job == null) {
            log.info("文件处理任务跳过执行（已被抢占或非待处理状态）: jobId={}", jobId);
            return;
        }

        FileJobResult jobResult;
        try {
            // 校验源文件记录存在且处于可用状态
            FileObject sourceFile = fileObjectMapper.selectById(job.getSourceFileId());
            if (sourceFile == null || sourceFile.getStatus() != FileStatus.AVAILABLE) {
                throw new IllegalStateException("源文件不存在或已不可用: sourceFileId=" + job.getSourceFileId());
            }

            // 执行前先清理目标输出前缀下的残留对象，保证重试幂等性
            storageTransferService.deleteByPrefix(job.getOutputBucket(), job.getOutputPrefix());

            // 按任务类型分派具体处理器并获取强类型处理结果
            jobResult = switch (job.getJobType()) {
                case VIDEO_HLS -> videoHlsService.transcodeToHls(
                        jobId,
                        sourceFile.getBucket(),
                        sourceFile.getObjectKey(),
                        job.getOutputBucket(),
                        job.getOutputPrefix());
            };
        } catch (RuntimeException ex) {
            log.error("文件处理任务执行失败: jobId={}, jobType={}, sourceFileId={}", jobId, job.getJobType(),
                    job.getSourceFileId(), ex);

            // 失败后清理已上传的部分半成品产物，避免产生孤儿文件
            storageTransferService.deleteByPrefixQuietly(job.getOutputBucket(), job.getOutputPrefix());
            String rawError = StringUtils.hasText(ex.getMessage())
                    ? ex.getMessage().strip()
                    : ex.getClass().getSimpleName();

            // 仅当任务仍处于处理中时推进为失败终态并静默广播失败事件
            fileJobSupport.markFailedAndPublish(job, FileJobStatus.PROCESSING, rawError, TimeUtils.utcNow());
            return;
        }

        // 仅当任务仍处于处理中时写入结果、推进为成功终态并静默广播成功事件
        fileJobSupport.markSucceededAndPublish(job, jobResult, TimeUtils.utcNow());
    }
}
