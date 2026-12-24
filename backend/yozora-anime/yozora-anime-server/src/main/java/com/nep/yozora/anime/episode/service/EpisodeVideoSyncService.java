package com.nep.yozora.anime.episode.service;

import com.nep.yozora.file.api.model.event.VideoTranscodeFinishedEvent;

/**
 * 分集视频转码终态同步服务
 */
public interface EpisodeVideoSyncService {

    /**
     * 按 (videoId, attempt) 幂等同步视频 HLS 转码终态结果
     *
     * @param event 视频转码终态领域事件
     */
    void syncTranscodeResult(VideoTranscodeFinishedEvent event);
}
