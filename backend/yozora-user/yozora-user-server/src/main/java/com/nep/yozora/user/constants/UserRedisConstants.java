package com.nep.yozora.user.constants;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.redis.utils.RedisKeyUtils;
import com.nep.yozora.user.model.enums.EmailCodePurpose;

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

    /** 邮箱验证码存储场景 */
    public static final String SCENE_EMAIL_CODE = "email-code";

    /** 邮箱验证码发送冷却场景 */
    public static final String SCENE_EMAIL_CODE_COOLDOWN = "email-code-cooldown";

    /** 邮箱验证码每日上限计数场景 */
    public static final String SCENE_EMAIL_CODE_DAILY = "email-code-daily";

    /** 敏感操作当前密码校验失败计数场景 */
    public static final String SCENE_PASSWORD_VERIFY_FAIL = "password-verify-fail";

    /** OAuth 授权状态临时存储场景 */
    public static final String SCENE_OAUTH_STATE = "oauth-state";

    /** OAuth 一次性换票临时存储场景 */
    public static final String SCENE_OAUTH_TICKET = "oauth-ticket";

    private static final DateTimeFormatter BASIC_UTC_DATE = DateTimeFormatter.BASIC_ISO_DATE;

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

    /**
     * 构造邮箱验证码存储键（按用途、可选归属账号与规范化邮箱隔离）
     */
    public static String emailCodeKey(EmailCodePurpose purpose, String normalizedEmail, Long ownerUserId) {
        Objects.requireNonNull(purpose, "验证码用途不能为空");
        requireEmail(normalizedEmail);
        String purposePart = purpose.name().toLowerCase(Locale.ROOT);
        if (ownerUserId != null) {
            return RedisKeyUtils.of(DOMAIN, SCENE_EMAIL_CODE, purposePart, String.valueOf(ownerUserId), normalizedEmail);
        }
        return RedisKeyUtils.of(DOMAIN, SCENE_EMAIL_CODE, purposePart, normalizedEmail);
    }

    /**
     * 构造敏感操作当前密码校验失败计数键（按账号类型与账号 ID 隔离）
     */
    public static String passwordVerifyFailKey(AccountType accountType, Long accountId) {
        Objects.requireNonNull(accountType, "账号类型不能为空");
        Objects.requireNonNull(accountId, "账号 ID 不能为空");
        return RedisKeyUtils.of(
                DOMAIN,
                SCENE_PASSWORD_VERIFY_FAIL,
                accountType.name().toLowerCase(Locale.ROOT),
                String.valueOf(accountId));
    }

    /**
     * 构造邮箱验证码发送冷却键（按用途与目标邮箱共享，防止多账号重复骚扰同一收件箱）
     */
    public static String emailCodeCooldownKey(EmailCodePurpose purpose, String normalizedEmail) {
        Objects.requireNonNull(purpose, "验证码用途不能为空");
        requireEmail(normalizedEmail);
        return RedisKeyUtils.of(
                DOMAIN,
                SCENE_EMAIL_CODE_COOLDOWN,
                purpose.name().toLowerCase(Locale.ROOT),
                normalizedEmail);
    }

    /**
     * 构造单邮箱 UTC 自然日发送次数计数键
     */
    public static String emailCodeDailyKey(String normalizedEmail, LocalDate utcDate) {
        requireEmail(normalizedEmail);
        Objects.requireNonNull(utcDate, "UTC 日期不能为空");
        return RedisKeyUtils.of(
                DOMAIN,
                SCENE_EMAIL_CODE_DAILY,
                utcDate.format(BASIC_UTC_DATE),
                normalizedEmail);
    }

    /**
     * 构造 OAuth 授权 state 存储键
     */
    public static String oauthStateKey(String state) {
        if (!StringUtils.hasText(state)) {
            throw new IllegalArgumentException("OAuth state 不能为空");
        }
        return RedisKeyUtils.of(DOMAIN, SCENE_OAUTH_STATE, state.strip());
    }

    /**
     * 构造 OAuth 一次性换票 ticket 存储键
     */
    public static String oauthTicketKey(String ticket) {
        if (!StringUtils.hasText(ticket)) {
            throw new IllegalArgumentException("OAuth ticket 不能为空");
        }
        return RedisKeyUtils.of(DOMAIN, SCENE_OAUTH_TICKET, ticket.strip());
    }

    private static void requireEmail(String normalizedEmail) {
        if (!StringUtils.hasText(normalizedEmail)) {
            throw new IllegalArgumentException("邮箱不能为空");
        }
    }
}