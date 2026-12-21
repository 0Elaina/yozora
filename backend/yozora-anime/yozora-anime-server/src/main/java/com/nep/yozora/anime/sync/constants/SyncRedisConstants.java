package com.nep.yozora.anime.sync.constants;

import com.nep.yozora.anime.common.constants.AnimeRedisConstants;

/**
 * 番剧同步子域 Redis 键常量
 */
public final class SyncRedisConstants {

    private SyncRedisConstants() {
    }

    /** 定时追更任务互斥锁键 */
    public static final String SCHEDULED_SYNC_LOCK_KEY = AnimeRedisConstants.key("sync", "scheduled", "lock");

    /**
     * Bangumi 出站分布式限流键（携带限流窗口毫秒数，配置变更自动切桶）
     */
    public static String bangumiRateLimitKey(long intervalMillis) {
        return AnimeRedisConstants.key("sync", "ratelimit", "bangumi", String.valueOf(intervalMillis));
    }
}
