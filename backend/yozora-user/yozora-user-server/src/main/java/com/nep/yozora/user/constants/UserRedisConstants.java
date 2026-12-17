package com.nep.yozora.user.constants;

import java.util.Locale;
import java.util.Objects;

import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.redis.utils.RedisKeyUtils;

public final class UserRedisConstants {

    private UserRedisConstants() {
    }

    /** 用户服务Redis域命名空间 */
    public static final String DOMAIN = "user";

    /** 登录失败防爆破计数场景 */
    public static final String SCENE_LOGIN_FAIL = "login-fail";

    /** 未知客户端IP默认占位值 */
    private static final String UNKNOWN_IP = "unknown";

    /** 刷新令牌宽限期场景 */
    public static final String SCENE_REFRESH_GRACE = "refresh-grace";

    /** 会话清理分布式锁场景 */
    public static final String SCENE_SESSION_CLEANUP_LOCK = "session-cleanup-lock";

    /**
     * 构造登录失败计数键，按账号类型、用户名与客户端IP隔离
     *
     * @param accountType 账号类型
     * @param username    登录用户名
     * @param clientIp    客户端IP
     * @return 规范化后的完整Redis键
     */
    public static String loginFailKey(AccountType accountType, String username, String clientIp) {
        // 校验账号类型非空
        Objects.requireNonNull(accountType, "账号类型不能为空");
        // 校验用户名非空白
        if (!StringUtils.hasText(username)) {
            throw new IllegalArgumentException("用户名不能为空");
        }
        // 规范化客户端IP，为空时使用默认占位值
        String normalizedIp = StringUtils.hasText(clientIp) ? clientIp.strip() : UNKNOWN_IP;
        // 拼接完整登录失败计数键
        return RedisKeyUtils.of(
                DOMAIN,
                SCENE_LOGIN_FAIL,
                accountType.name().toLowerCase(Locale.ROOT),
                username.strip(),
                normalizedIp);
    }

    /**
     * 构造刷新令牌宽限期缓存键
     *
     * @param refreshJti 刷新令牌唯一标识
     * @return 规范化后的完整Redis键
     */
    public static String refreshGraceKey(String refreshJti) {
        // 校验刷新令牌标识非空白
        if (!StringUtils.hasText(refreshJti)) {
            throw new IllegalArgumentException("刷新令牌标识不能为空");
        }
        // 拼接刷新令牌宽限期键
        return RedisKeyUtils.of(DOMAIN, SCENE_REFRESH_GRACE, refreshJti.strip());
    }

    /**
     * 构造会话清理任务的分布式锁键
     *
     * @return 规范化后的完整Redis键
     */
    public static String sessionCleanupLockKey() {
        // 拼接会话清理分布式锁键
        return RedisKeyUtils.of(DOMAIN, SCENE_SESSION_CLEANUP_LOCK);
    }
}