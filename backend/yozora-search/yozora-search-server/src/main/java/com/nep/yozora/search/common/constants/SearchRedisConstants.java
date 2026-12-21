package com.nep.yozora.search.common.constants;

/**
 * 搜索服务 Redis Key 常量（遵循 yozora:search:* 前缀规范）
 */
public final class SearchRedisConstants {

    private SearchRedisConstants() {
    }

    public static final String ANIME_INDEX_WRITE_LOCK_KEY = "yozora:search:anime:index:write:lock";

    public static final String ANIME_REINDEX_LOCK_KEY = "yozora:search:anime:reindex:lock";

    public static final String ANIME_REINDEX_STATUS_KEY = "yozora:search:anime:reindex:status";

    public static final String ANIME_REINDEX_WINDOW_IDS_KEY = "yozora:search:anime:reindex:window-ids";

    public static final String ANIME_RANKING_VERSION_KEY = "yozora:search:ranking:anime:version";

    public static String animeRankingKey(String version, String type, Long categoryId) {
        String categorySegment = categoryId != null ? String.valueOf(categoryId) : "all";
        return "yozora:search:ranking:anime:v" + version + ":" + type + ":" + categorySegment;
    }
}
