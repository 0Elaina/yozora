package com.nep.yozora.file.api.model.event;

import java.time.OffsetDateTime;

import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;

import lombok.Builder;

@Builder
public record FileJobFinishedEvent(
        Long jobId,
        FileJobType jobType,
        Long sourceFileId,
        FileJobStatus status,
        VideoHlsResultDTO videoHlsResult,
        String errorMessage,
        OffsetDateTime finishedAt) {

}
