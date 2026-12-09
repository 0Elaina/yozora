package com.nep.yozora.anime.constants;

import com.nep.yozora.common.redis.utils.RedisKeyUtils;

/**
 * 番剧服务 Redis 常量与键构造工具
 */
public final class AnimeRedisConstants {

    private AnimeRedisConstants() {
    }

    /** 番剧服务 Redis 域命名空间 */
    public static final String DOMAIN = "anime";

    /** 分类缓存场景 */
    public static final String SCENE_CATEGORIES = "categories";

    /** 标签缓存场景 */
    public static final String SCENE_TAGS = "tags";

    /** C 端公开列表分段 */
    public static final String SEGMENT_PUBLIC = "public";

    /**
     * 构造 C 端公开分类列表缓存键
     *
     * @return 完整 Redis 键
     */
    public static String publicCategoriesKey() {
        return RedisKeyUtils.of(DOMAIN, SCENE_CATEGORIES, SEGMENT_PUBLIC);
    }

    /**
     * 构造 C 端公开标签列表缓存键
     *
     * @return 完整 Redis 键
     */
    public static String publicTagsKey() {
        return RedisKeyUtils.of(DOMAIN, SCENE_TAGS, SEGMENT_PUBLIC);
    }
}
