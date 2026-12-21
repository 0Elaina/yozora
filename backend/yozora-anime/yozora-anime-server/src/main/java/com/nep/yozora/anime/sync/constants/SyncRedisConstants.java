package com.nep.yozora.anime.sync.constants;

import com.nep.yozora.anime.common.constants.AnimeRedisConstants;

/**
 * 番剧同步子域 Redis 键常量
 */
public final class SyncRedisConstants {

    private SyncRedisConstants() {
    }

    /** 批量/定时同步任务互斥锁键（防止多个批量导入或定时追更任务并发击穿外部源限流） */
    public static final String SYNC_JOB_LOCK_KEY = AnimeRedisConstants.key("sync", "job", "lock");
}
