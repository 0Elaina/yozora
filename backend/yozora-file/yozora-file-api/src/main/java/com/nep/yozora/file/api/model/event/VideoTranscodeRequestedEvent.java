package com.nep.yozora.file.api.model.event;

/**
 * 视频 HLS 异步转码请求事件（上游经 Outbox 投递至文件服务工作交换机）
 */
public record VideoTranscodeRequestedEvent(
        Long videoId,
        Integer attempt,
        Long sourceFileId,
        String outputPrefix) {
}
