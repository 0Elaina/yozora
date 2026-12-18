package com.nep.yozora.anime.episode.service;

import java.util.Collection;

import com.nep.yozora.file.api.model.event.FileJobFinishedEvent;

/**
 * 分集视频转码结果同步服务
 */
public interface EpisodeVideoSyncService {

    /**
     * 同步单个文件处理任务终态事件（直接复用批量同步实现）
     *
     * @param event 文件处理任务终态事件
     */
    void syncJobResult(FileJobFinishedEvent event);

    /**
     * 批量同步文件处理任务终态事件，采用批量读写与统一分集行锁完成状态收敛与缓存清理
     *
     * @param events 文件处理任务终态事件集合
     * @return 实际完成终态推进的分集视频条数
     */
    int syncJobResults(Collection<FileJobFinishedEvent> events);
}
