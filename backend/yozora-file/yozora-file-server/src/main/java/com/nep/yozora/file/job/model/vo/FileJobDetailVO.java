package com.nep.yozora.file.job.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;
import com.nep.yozora.file.job.model.entity.FileProcessJob;

import lombok.Builder;

/**
 * 管理端文件处理任务详情完整视图
 */
@Builder
public record FileJobDetailVO(
        String id,
        FileJobType jobType,
        String sourceFileId,
        String sourceOriginalName,
        String specKey,
        FileJobStatus status,
        Integer attemptCount,
        String outputPrefix,
        FileJobResultVO result,
        String errorMessage,
        OffsetDateTime startedAt,
        OffsetDateTime finishedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static FileJobDetailVO of(FileProcessJob job, String sourceOriginalName, FileJobResultVO result) {
        return builder()
                .id(String.valueOf(job.getId()))
                .jobType(job.getJobType())
                .sourceFileId(String.valueOf(job.getSourceFileId()))
                .sourceOriginalName(sourceOriginalName)
                .specKey(job.getSpecKey())
                .status(job.getStatus())
                .attemptCount(job.getAttemptCount())
                .outputPrefix(job.getOutputPrefix())
                .result(result)
                .errorMessage(job.getErrorMessage())
                .startedAt(job.getStartedAt())
                .finishedAt(job.getFinishedAt())
                .createdAt(job.getCreatedAt())
                .updatedAt(job.getUpdatedAt())
                .build();
    }
}
