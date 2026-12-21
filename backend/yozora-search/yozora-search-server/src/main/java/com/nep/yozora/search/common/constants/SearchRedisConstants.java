package com.nep.yozora.search.common.constants;

/**
 * 搜索服务 Redis Key 常量（遵循 yozora:search:* 前缀规范）
 */
public final class SearchRedisConstants {

    private SearchRedisConstants() {
    }

    public static final String ANIME_ALIAS_INIT_LOCK_KEY = "yozora:search:anime:alias:init:lock";

    public static final String ANIME_REINDEX_LOCK_KEY = "yozora:search:anime:reindex:lock";

    public static final String ANIME_REINDEX_STATUS_KEY = "yozora:search:anime:reindex:status";

    public static final String ANIME_REINDEX_WINDOW_IDS_KEY = "yozora:search:anime:reindex:window-ids";
}
