package com.nep.yozora.anime.tag.constants;

import com.nep.yozora.anime.common.constants.AnimeRedisConstants;

/**
 * 番剧标签子域 Redis 缓存键常量
 */
public final class TagRedisConstants {

    private TagRedisConstants() {
    }

    /** C 端公开标签列表缓存键 */
    public static final String PUBLIC_LIST_KEY = AnimeRedisConstants.key("tags", "public");
}
