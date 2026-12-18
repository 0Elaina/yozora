package com.nep.yozora.anime.category.constants;

import com.nep.yozora.anime.common.constants.AnimeRedisConstants;

/**
 * 番剧分类子域 Redis 缓存键常量
 */
public final class CategoryRedisConstants {

    private CategoryRedisConstants() {
    }

    /** C 端公开分类列表缓存键 */
    public static final String PUBLIC_LIST_KEY = AnimeRedisConstants.key("categories", "public");
}
