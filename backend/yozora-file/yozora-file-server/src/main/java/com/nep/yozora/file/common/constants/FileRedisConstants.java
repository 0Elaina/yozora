package com.nep.yozora.file.common.constants;

import com.nep.yozora.common.redis.utils.RedisKeyUtils;

/**
 * 文件服务 Redis 键常量（遵循 yozora:file:* 前缀规范）
 */
public final class FileRedisConstants {

    private FileRedisConstants() {
    }

    /** 文件资产定时清理互斥锁键 */
    public static final String ASSET_CLEANUP_LOCK_KEY = RedisKeyUtils.of("file", "cleanup", "lock");

    /** 分片上传会话过期清理互斥锁键 */
    public static final String MULTIPART_CLEANUP_LOCK_KEY = RedisKeyUtils.of("file", "multipart", "cleanup", "lock");

    /** 文件异步处理任务清理与补投互斥锁键 */
    public static final String JOB_CLEANUP_LOCK_KEY = RedisKeyUtils.of("file", "job", "cleanup", "lock");
}
