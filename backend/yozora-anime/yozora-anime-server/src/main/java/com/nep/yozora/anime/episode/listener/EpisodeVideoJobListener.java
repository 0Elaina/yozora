package com.nep.yozora.anime.episode.listener;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.nep.yozora.anime.episode.constants.EpisodeVideoConstants;
import com.nep.yozora.anime.episode.service.EpisodeVideoSyncService;
import com.nep.yozora.common.core.utils.NumberUtils;
import com.nep.yozora.file.api.model.event.VideoTranscodeFinishedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 文件服务视频转码终态事件监听器
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EpisodeVideoJobListener {
    private final EpisodeVideoSyncService episodeVideoSyncService;

    @RabbitListener(queues = EpisodeVideoConstants.VIDEO_TRANSCODE_FINISHED_QUEUE)
    public void onVideoTranscodeFinished(VideoTranscodeFinishedEvent event) {
        if (event == null || !NumberUtils.isPositive(event.videoId())) {
            log.warn("忽略非法视频转码终态事件: event={}", event);
            return;
        }
        episodeVideoSyncService.syncTranscodeResult(event);
    }
}
