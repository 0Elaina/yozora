package com.nep.yozora.file.api.model.dto;

import java.time.OffsetDateTime;

import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;

import lombok.Builder;

/**
 * 文件处理任务内部视图模型
 */
@Builder
public record FileJobDTO(
        Long id,
        FileJobType jobType,
        Long sourceFileId,
        String specKey,
        FileJobStatus status,
        Integer attemptCount,
        String outputPrefix,
        VideoHlsResultDTO videoHlsResult,
        String errorMessage,
        OffsetDateTime startedAt,
        OffsetDateTime finishedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
}
