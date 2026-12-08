package com.nep.yozora.user.constants;

import java.util.Locale;
import java.util.Objects;

import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.redis.utils.RedisKeyUtils;

/**
 * 用户与认证服务 Redis 常量与键构造工具
 */
public final class UserRedisConstants {

    private UserRedisConstants() {
    }

    /** 用户服务 Redis 域命名空间 */
    public static final String DOMAIN = "user";

    /** 登录失败防爆破计数场景 */
    public static final String SCENE_LOGIN_FAIL = "login-fail";

    private static final String UNKNOWN_IP = "unknown";

    /**
     * 构造登录失败计数键（按账号类型 + 用户名 + 客户端 IP 隔离）
     *
     * @param accountType 账号类型
     * @param username    登录用户名
     * @param clientIp    客户端 IP
     * @return 规范化后的完整 Redis 键
     */
    public static String loginFailKey(AccountType accountType, String username, String clientIp) {
        Objects.requireNonNull(accountType, "账号类型不能为空");
        if (!StringUtils.hasText(username)) {
            throw new IllegalArgumentException("用户名不能为空");
        }
        String normalizedIp = StringUtils.hasText(clientIp) ? clientIp.strip() : UNKNOWN_IP;
        return RedisKeyUtils.of(
                DOMAIN,
                SCENE_LOGIN_FAIL,
                accountType.name().toLowerCase(Locale.ROOT),
                username.strip().toLowerCase(Locale.ROOT),
                normalizedIp);
    }
}
