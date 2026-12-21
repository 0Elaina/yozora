package com.nep.yozora.search.common.constants;

/**
 * 搜索服务级 MQ 队列与服务标识常量
 */
public final class SearchMqConstants {

    private SearchMqConstants() {
    }

    public static final String SERVICE_NAME = "yozora.search";

    public static final String ANIME_SYNC_QUEUE = "yozora.search.anime.sync.queue";

    public static final String INTERACTION_STATS_SYNC_QUEUE = "yozora.search.interaction.stats.sync.queue";
}
