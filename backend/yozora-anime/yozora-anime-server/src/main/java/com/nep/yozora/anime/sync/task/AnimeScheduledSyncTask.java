package com.nep.yozora.anime.sync.task;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.sync.service.AnimeSyncJobService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 番剧外部数据源定时追更任务（仅刷新已关联且允许自动追更的未完结番剧）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnimeScheduledSyncTask {

    private final AnimeSyncProperties syncProperties;
    private final AnimeSyncJobService syncJobService;

    @Scheduled(cron = "${yozora.anime.sync.scheduled.cron:0 0 4 * * ?}")
    public void run() {
        if (!syncProperties.scheduled().enabled()) {
            return;
        }
        try {
            syncJobService.runScheduledSync();
        } catch (RuntimeException ex) {
            log.error("执行番剧定时追更任务异常: {}", ex.getMessage(), ex);
        }
    }
}
