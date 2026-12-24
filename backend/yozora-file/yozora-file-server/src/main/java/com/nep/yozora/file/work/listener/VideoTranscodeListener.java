package com.nep.yozora.file.work.listener;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.utils.NumberUtils;
import com.nep.yozora.file.api.model.event.VideoTranscodeRequestedEvent;
import com.nep.yozora.file.work.constants.FileWorkMqConstants;
import com.nep.yozora.file.work.service.VideoTranscodeWorkerService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 视频 HLS 转码工作消息监听器
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VideoTranscodeListener {

    private final VideoTranscodeWorkerService videoTranscodeWorkerService;

    @RabbitListener(
            queues = FileWorkMqConstants.VIDEO_TRANSCODE_QUEUE,
            containerFactory = FileWorkMqConstants.VIDEO_TRANSCODE_LISTENER_FACTORY)
    public void onVideoTranscodeRequested(VideoTranscodeRequestedEvent event) {
        if (event == null
                || !NumberUtils.isPositive(event.videoId())
                || event.attempt() == null || event.attempt() <= 0
                || !NumberUtils.isPositive(event.sourceFileId())
                || !StringUtils.hasText(event.outputPrefix())) {
            log.warn("忽略非法视频转码请求消息: event={}", event);
            return;
        }
        videoTranscodeWorkerService.process(event);
    }
}
