package com.nep.yozora.file.api.model.event;

import java.time.OffsetDateTime;

import com.nep.yozora.file.api.model.dto.FileJobResult;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;

import lombok.Builder;

@Builder
public record FileJobFinishedEvent(
        Long jobId,
        FileJobType jobType,
        Long sourceFileId,
        FileJobStatus status,
        FileJobResult result,
        String errorMessage,
        OffsetDateTime finishedAt) {

}
