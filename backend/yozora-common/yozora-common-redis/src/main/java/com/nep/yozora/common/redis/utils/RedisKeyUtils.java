package com.nep.yozora.common.redis.utils;

import org.springframework.util.StringUtils;

public final class RedisKeyUtils {

    public static final String PREFIX = "yozora";
    private static final String DELIMITER = ":";

    private RedisKeyUtils() {
    }

    /**
     * 按统一规范拼接 Redis 键
     *
     * @param domain 业务域名称
     * @param parts  键的其余组成部分
     * @return 拼接后的完整 Redis 键
     * @throws IllegalArgumentException 业务域或任意分段为空时抛出
     */
    public static String of(String domain, Object... parts) {
        // 校验业务域不能为空白
        if (!StringUtils.hasText(domain)) {
            throw new IllegalArgumentException("Redis key 业务域不能为空");
        }
        // 拼接前缀与业务域
        StringBuilder sb = new StringBuilder(PREFIX).append(DELIMITER).append(domain.strip());
        if (parts != null) {
            // 校验并依次拼接各个分段
            for (Object part : parts) {
                if (part == null) {
                    throw new IllegalArgumentException("Redis key 分段不能为 null");
                }
                String segment = String.valueOf(part).strip();
                if (!StringUtils.hasText(segment)) {
                    throw new IllegalArgumentException("Redis key 分段不能为空");
                }
                sb.append(DELIMITER).append(segment);
            }
        }
        return sb.toString();
    }
}