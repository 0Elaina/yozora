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

    /** 过期分片会话记录定时清理互斥锁键 */
    public static final String SESSION_CLEANUP_LOCK_KEY = RedisKeyUtils.of("file", "session", "cleanup", "lock");

    /** 文件异步处理任务清理与补投互斥锁键 */
    public static final String JOB_CLEANUP_LOCK_KEY = RedisKeyUtils.of("file", "job", "cleanup", "lock");

    /**
     * 生成单文件预签名上传短期凭证 Redis 键
     *
     * @param fileId 预分配文件主键 ID
     * @return Redis 键
     */
    public static String uploadTicketKey(Long fileId) {
        return RedisKeyUtils.of("file", "upload", String.valueOf(fileId));
    }
}
