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
}
