package com.nep.yozora.file.job.support;

import java.time.OffsetDateTime;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.StrUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.FileJobDTO;
import com.nep.yozora.file.api.model.dto.FileJobResult;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;
import com.nep.yozora.file.api.model.event.FileJobFinishedEvent;
import com.nep.yozora.file.job.constants.FileJobConstants;
import com.nep.yozora.file.job.mapper.FileProcessJobMapper;
import com.nep.yozora.file.job.model.entity.FileProcessJob;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 文件处理任务通用支撑组件
 * 封装任务调度投递失败兜底、终态 CAS 状态收敛与领域事件静默广播
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileJobSupport {
    private final FileProcessJobMapper fileProcessJobMapper;
    private final FileJobEventPublisher fileJobEventPublisher;

    /**
     * 投递任务异步调度消息，投递失败时将待处理任务回置为失败状态并抛出服务不可用异常
     *
     * @param jobId   任务主键 ID
     * @param jobType 任务类型
     */
    public void dispatchOrMarkFailed(Long jobId, FileJobType jobType) {
        try {
            fileJobEventPublisher.publishDispatch(jobType, jobId);
        } catch (RuntimeException ex) {
            log.error("投递文件处理调度消息失败，回置任务为失败状态: jobId={}, jobType={}", jobId, jobType, ex);
            String rawMessage = StringUtils.hasText(ex.getMessage())
                    ? ex.getMessage().strip()
                    : ex.getClass().getSimpleName();
            String errorMessage = StrUtils.limit(
                    "投递异步处理消息失败: " + rawMessage,
                    FileJobConstants.MAX_ERROR_MESSAGE_LENGTH);
            markFailed(jobId, FileJobStatus.PENDING, errorMessage, TimeUtils.utcNow());
            throw new BusinessException(ApiCode.SERVICE_UNAVAILABLE, "投递异步处理任务失败，请稍后重试");
        }
    }

    /**
     * 将处理中任务 CAS 更新为成功终态并静默广播完成事件
     *
     * @param job        任务快照
     * @param result     强类型任务结果
     * @param finishedAt 完成时间 (UTC)
     * @return 更新成功的记录数
     */
    public int markSucceededAndPublish(FileProcessJob job, FileJobResult result, OffsetDateTime finishedAt) {
        int updated = fileProcessJobMapper.update(null, new LambdaUpdateWrapper<FileProcessJob>()
                .eq(FileProcessJob::getId, job.getId())
                .eq(FileProcessJob::getStatus, FileJobStatus.PROCESSING)
                .set(FileProcessJob::getStatus, FileJobStatus.SUCCEEDED)
                .set(FileProcessJob::getResult, result, PgJsonbTypeHandler.MAPPING)
                .set(FileProcessJob::getErrorMessage, null)
                .set(FileProcessJob::getFinishedAt, finishedAt)
                .set(FileProcessJob::getUpdatedAt, finishedAt));

        if (updated > 0) {
            fileJobEventPublisher.publishFinishedQuietly(FileJobFinishedEvent.builder()
                    .jobId(job.getId())
                    .jobType(job.getJobType())
                    .sourceFileId(job.getSourceFileId())
                    .status(FileJobStatus.SUCCEEDED)
                    .result(result)
                    .errorMessage(null)
                    .finishedAt(finishedAt)
                    .build());
        }
        return updated;
    }

    /**
     * 按预期前置状态将任务 CAS 更新为失败终态并静默广播失败事件
     *
     * @param job             任务快照
     * @param expectedStatus  预期前置状态
     * @param rawErrorMessage 原始错误摘要（自动截断至字段上限）
     * @param failedAt        失败时间 (UTC)
     * @return 更新成功的记录数
     */
    public int markFailedAndPublish(
            FileProcessJob job,
            FileJobStatus expectedStatus,
            String rawErrorMessage,
            OffsetDateTime failedAt) {
        String errorMessage = StrUtils.limit(rawErrorMessage, FileJobConstants.MAX_ERROR_MESSAGE_LENGTH);
        int updated = markFailed(job.getId(), expectedStatus, errorMessage, failedAt);

        if (updated > 0) {
            fileJobEventPublisher.publishFinishedQuietly(FileJobFinishedEvent.builder()
                    .jobId(job.getId())
                    .jobType(job.getJobType())
                    .sourceFileId(job.getSourceFileId())
                    .status(FileJobStatus.FAILED)
                    .result(null)
                    .errorMessage(errorMessage)
                    .finishedAt(failedAt)
                    .build());
        }
        return updated;
    }

    /**
     * 根据幂等键查询文件处理任务并校验参数一致性
     * 幂等键为空或未命中记录时返回空，命中但核心参数不匹配时抛出冲突异常
     *
     * @param key          任务幂等键
     * @param sourceFileId 源文件主键标识
     * @param jobType      文件任务类型
     * @param specKey      处理规格标识
     * @return 匹配的文件处理任务信息，未找到时返回空
     */
    public FileJobDTO findByKey(String key, Long sourceFileId, FileJobType jobType, String specKey) {
        // 幂等键为空时直接返回
        if (!StringUtils.hasText(key)) {
            return null;
        }

        // 按幂等键查询已存在的任务记录
        FileProcessJob job = fileProcessJobMapper.selectOne(new LambdaQueryWrapper<FileProcessJob>()
                .eq(FileProcessJob::getKey, key));

        if (job == null) {
            return null;
        }

        // 校验已有任务的源文件、类型与规格是否与本次请求一致，防止幂等键冲突
        if (!job.getSourceFileId().equals(sourceFileId) ||
                job.getJobType() != jobType ||
                !specKey.equals(job.getSpecKey())) {
            throw new BusinessException(FileApiCode.FILE_JOB_KEY_CONFLICT);
        }

        return job.toDTO();
    }

    private int markFailed(Long jobId, FileJobStatus expectedStatus, String errorMessage, OffsetDateTime failedAt) {
        return fileProcessJobMapper.update(null, new LambdaUpdateWrapper<FileProcessJob>()
                .eq(FileProcessJob::getId, jobId)
                .eq(FileProcessJob::getStatus, expectedStatus)
                .set(FileProcessJob::getStatus, FileJobStatus.FAILED)
                .set(FileProcessJob::getErrorMessage, errorMessage)
                .set(FileProcessJob::getFinishedAt, failedAt)
                .set(FileProcessJob::getUpdatedAt, failedAt));
    }
}
