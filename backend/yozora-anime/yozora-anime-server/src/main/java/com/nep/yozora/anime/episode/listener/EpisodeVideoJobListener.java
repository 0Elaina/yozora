package com.nep.yozora.anime.episode.listener;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.nep.yozora.anime.episode.constants.EpisodeVideoConstants;
import com.nep.yozora.anime.episode.service.EpisodeVideoSyncService;
import com.nep.yozora.common.core.utils.NumberUtils;
import com.nep.yozora.file.api.model.event.FileJobFinishedEvent;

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

    /**
     * 消费文件处理任务终态事件并同步分集视频状态与播放源
     *
     * @param event 文件处理任务终态领域事件
     */
    @RabbitListener(queues = EpisodeVideoConstants.FILE_JOB_FINISHED_QUEUE)
    public void onFileJobFinished(FileJobFinishedEvent event) {
        if (event == null || !NumberUtils.isPositive(event.jobId())) {
            log.warn("忽略非法文件处理终态事件: event={}", event);
            return;
        }
        episodeVideoSyncService.syncJobResult(event);
    }
}
