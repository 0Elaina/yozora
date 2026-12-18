package com.nep.yozora.anime.common.constants;

import com.nep.yozora.common.redis.utils.RedisKeyUtils;

/**
 * 番剧服务 Redis 域命名空间常量与键构造工具
 */
public final class AnimeRedisConstants {

    private AnimeRedisConstants() {
    }

    /** 番剧服务 Redis 域命名空间 */
    public static final String DOMAIN = "anime";

    /**
     * 构造番剧服务下的规范 Redis 键
     *
     * @param parts 域后的键分段
     * @return 完整 Redis 键
     */
    public static String key(Object... parts) {
        return RedisKeyUtils.of(DOMAIN, parts);
    }
}
