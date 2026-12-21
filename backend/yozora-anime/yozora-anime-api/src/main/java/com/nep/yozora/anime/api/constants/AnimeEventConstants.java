package com.nep.yozora.anime.api.constants;

/**
 * 番剧服务对外领域事件 MQ 常量
 */
public final class AnimeEventConstants {

    private AnimeEventConstants() {
    }

    public static final String EXCHANGE = "yozora.anime.events";

    public static final String EVENT_TYPE_ANIME_CHANGED = "ANIME_CHANGED";

    public static final String ROUTING_KEY_ANIME_CHANGED = "anime.catalog.changed";

    public static final String ROUTING_KEY_ANIME_ALL = "anime.#";
}
