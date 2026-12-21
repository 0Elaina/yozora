package com.nep.yozora.search.ranking.listener;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.nep.yozora.search.common.event.AnimeIndexRebuiltEvent;
import com.nep.yozora.search.ranking.support.AnimeRankingCacheManager;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 监听番剧索引全量重建完成事件，自动刷新排行榜缓存版本
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RankingCacheEventListener {

    private final AnimeRankingCacheManager cacheManager;

    @EventListener
    public void onAnimeIndexRebuilt(AnimeIndexRebuiltEvent event) {
        try {
            String newVersion = cacheManager.evictAll();
            log.info("番剧索引全量重建完成后已自动刷新排行榜缓存: taskId={}, newVersion={}",
                    event.taskId(), newVersion);
        } catch (RuntimeException ex) {
            log.warn("番剧索引全量重建后刷新排行榜缓存失败（将在短 TTL 后自动过期）: taskId={}",
                    event.taskId(), ex);
        }
    }
}
