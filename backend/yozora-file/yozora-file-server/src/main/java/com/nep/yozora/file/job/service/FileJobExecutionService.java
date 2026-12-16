package com.nep.yozora.file.job.service;

import java.time.OffsetDateTime;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.utils.StrUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;
import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.event.FileJobFinishedEvent;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.common.storage.StorageTransferService;
import com.nep.yozora.file.job.constants.FileJobConstants;
import com.nep.yozora.file.job.mapper.FileProcessJobMapper;
import com.nep.yozora.file.job.model.entity.FileProcessJob;
import com.nep.yozora.file.job.support.FileJobEventPublisher;
import com.nep.yozora.file.video.service.VideoHlsService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileJobExecutionService {
    private final FileProcessJobMapper fileProcessJobMapper;
    private final FileObjectMapper fileObjectMapper;
    private final StorageTransferService storageTransferService;
    private final VideoHlsService videoHlsService;
    private final FileJobEventPublisher fileJobEventPublisher;
    private final JsonMapper jsonMapper;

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

        VideoHlsResultDTO videoHlsResult = null;
        JsonNode resultNode = null;
        try {
            // 校验源文件记录存在且处于可用状态
            FileObject sourceFile = fileObjectMapper.selectById(job.getSourceFileId());
            if (sourceFile == null || sourceFile.getStatus() != FileStatus.AVAILABLE) {
                throw new IllegalStateException("源文件不存在或已不可用: sourceFileId=" + job.getSourceFileId());
            }

            // 执行前先清理目标输出前缀下的残留对象，保证重试幂等性
            storageTransferService.deleteByPrefix(job.getOutputBucket(), job.getOutputPrefix());

            // 按任务类型分派具体处理器并序列化结构化结果
            switch (job.getJobType()) {
                case VIDEO_HLS -> {
                    videoHlsResult = videoHlsService.transcodeToHls(
                            jobId,
                            sourceFile.getBucket(),
                            sourceFile.getObjectKey(),
                            job.getOutputBucket(),
                            job.getOutputPrefix());
                    resultNode = jsonMapper.valueToTree(videoHlsResult);
                }
            }

        } catch (RuntimeException ex) {
            log.error("文件处理任务执行失败: jobId={}, jobType={}, sourceFileId={}", jobId, job.getJobType(),
                    job.getSourceFileId(), ex);

            // 失败后清理已上传的部分半成品产物，避免产生孤儿文件
            storageTransferService.deleteByPrefixQuietly(job.getOutputBucket(), job.getOutputPrefix());
            // 提取并截断错误摘要信息以适配数据库字段长度限制
            String errorMessage = StrUtils.limit(
                    StringUtils.hasText(ex.getMessage()) ? ex.getMessage().strip() : ex.getClass().getSimpleName(),
                    FileJobConstants.MAX_ERROR_MESSAGE_LENGTH);
            OffsetDateTime failedAt = TimeUtils.utcNow();

            // 仅当任务仍处于处理中时推进为失败终态，防止覆盖外部状态变更
            int updated = fileProcessJobMapper.update(null, new LambdaUpdateWrapper<FileProcessJob>()
                    .eq(FileProcessJob::getId, jobId)
                    .eq(FileProcessJob::getStatus, FileJobStatus.PROCESSING)
                    .set(FileProcessJob::getStatus, FileJobStatus.FAILED)
                    .set(FileProcessJob::getErrorMessage, errorMessage)
                    .set(FileProcessJob::getFinishedAt, failedAt)
                    .set(FileProcessJob::getUpdatedAt, failedAt));

            // 终态落库成功后静默广播失败事件通知下游业务
            if (updated > 0) {
                fileJobEventPublisher.publishFinishedQuietly(FileJobFinishedEvent.builder()
                        .jobId(jobId)
                        .jobType(job.getJobType())
                        .sourceFileId(job.getSourceFileId())
                        .status(FileJobStatus.FAILED)
                        .videoHlsResult(null)
                        .errorMessage(errorMessage)
                        .finishedAt(failedAt)
                        .build());
            }
            return;
        }

        // 仅当任务仍处于处理中时写入结果并推进为成功终态
        OffsetDateTime finishedAt = TimeUtils.utcNow();
        int updated = fileProcessJobMapper.update(null, new LambdaUpdateWrapper<FileProcessJob>()
                .eq(FileProcessJob::getId, jobId)
                .eq(FileProcessJob::getStatus, FileJobStatus.PROCESSING)
                .set(FileProcessJob::getStatus, FileJobStatus.SUCCEEDED)
                .set(FileProcessJob::getResult, resultNode, PgJsonbTypeHandler.MAPPING)
                .set(FileProcessJob::getErrorMessage, null)
                .set(FileProcessJob::getFinishedAt, finishedAt)
                .set(FileProcessJob::getUpdatedAt, finishedAt));

        // 终态落库成功后静默广播成功事件通知下游业务
        if (updated > 0) {
            fileJobEventPublisher.publishFinishedQuietly(FileJobFinishedEvent.builder()
                    .jobId(jobId)
                    .jobType(job.getJobType())
                    .sourceFileId(job.getSourceFileId())
                    .status(FileJobStatus.SUCCEEDED)
                    .videoHlsResult(videoHlsResult)
                    .errorMessage(null)
                    .finishedAt(finishedAt)
                    .build());
        }
    }
}