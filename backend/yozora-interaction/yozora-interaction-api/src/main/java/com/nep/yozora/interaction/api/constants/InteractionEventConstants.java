package com.nep.yozora.interaction.api.constants;

/**
 * 互动服务对外领域事件 MQ 常量
 */
public final class InteractionEventConstants {

    private InteractionEventConstants() {
    }

    public static final String EXCHANGE = "yozora.interaction.events";

    public static final String EVENT_TYPE_ANIME_STATS_CHANGED = "ANIME_STATS_CHANGED";

    public static final String ROUTING_KEY_ANIME_STATS_CHANGED = "interaction.stats.changed";

    public static final String ROUTING_KEY_ANIME_STATS_ALL = "interaction.stats.#";
}
