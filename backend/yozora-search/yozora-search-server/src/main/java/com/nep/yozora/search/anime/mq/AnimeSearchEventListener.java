package com.nep.yozora.search.anime.mq;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.nep.yozora.anime.api.model.event.AnimeChangedEvent;
import com.nep.yozora.interaction.api.model.event.AnimeStatsChangedEvent;
import com.nep.yozora.search.anime.service.AnimeIndexSyncService;
import com.nep.yozora.search.common.constants.SearchMqConstants;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 番剧与互动领域事件监听器（消费瘦事件驱动 ES 索引实时增量同步）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnimeSearchEventListener {

    private final AnimeIndexSyncService animeIndexSyncService;

    @RabbitListener(queues = SearchMqConstants.ANIME_SYNC_QUEUE)
    public void onAnimeChanged(AnimeChangedEvent event) {
        if (event == null || event.animeIds() == null || event.animeIds().isEmpty()) {
            return;
        }
        log.info("收到番剧变更同步事件: count={}, occurredAt={}", event.animeIds().size(), event.occurredAt());
        animeIndexSyncService.syncAnimesFromEvent(event.animeIds());
    }

    @RabbitListener(queues = SearchMqConstants.INTERACTION_STATS_SYNC_QUEUE)
    public void onAnimeStatsChanged(AnimeStatsChangedEvent event) {
        if (event == null || event.animeIds() == null || event.animeIds().isEmpty()) {
            return;
        }
        log.debug("收到番剧互动统计变更事件: count={}, occurredAt={}", event.animeIds().size(), event.occurredAt());
        animeIndexSyncService.syncStats(event.animeIds());
    }
}
