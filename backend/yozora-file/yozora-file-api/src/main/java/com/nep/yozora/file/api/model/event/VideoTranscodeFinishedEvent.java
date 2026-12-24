package com.nep.yozora.file.api.model.event;

import java.time.OffsetDateTime;

import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.api.model.enums.VideoTranscodeStatus;

import lombok.Builder;

/**
 * 视频 HLS 异步转码终态领域事件（文件服务经 Outbox 广播至主题交换机）
 */
@Builder
public record VideoTranscodeFinishedEvent(
        Long videoId,
        Integer attempt,
        Long sourceFileId,
        VideoTranscodeStatus status,
        VideoHlsResultDTO result,
        String errorMessage,
        OffsetDateTime finishedAt) {
}
