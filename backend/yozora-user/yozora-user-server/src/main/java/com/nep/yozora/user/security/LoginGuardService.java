package com.nep.yozora.user.security;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.config.properties.AuthProperties;
import com.nep.yozora.user.constants.UserRedisConstants;

import lombok.RequiredArgsConstructor;

/**
 * 登录防爆破守卫服务，基于 Redis 统计登录失败次数并执行锁定校验
 */
@Service
@RequiredArgsConstructor
public class LoginGuardService {
    private final RedisHelper redisHelper;
    private final AuthProperties authProperties;

    /**
     * 校验当前登录主体是否未处于锁定状态
     *
     * @param accountType 账户类型
     * @param username    登录用户名
     * @param clientIp    客户端 IP 地址
     */
    public void assertNotLocked(AccountType accountType, String username, String clientIp) {
        assertKeyNotLocked(UserRedisConstants.loginFailKey(accountType, username, clientIp));
    }

    /**
     * 记录一次登录失败并刷新锁定窗口过期时间
     *
     * @param accountType 账户类型
     * @param username    登录用户名
     * @param clientIp    客户端 IP 地址
     */
    public void recordFailure(AccountType accountType, String username, String clientIp) {
        redisHelper.increment(
                UserRedisConstants.loginFailKey(accountType, username, clientIp),
                1L,
                authProperties.loginLockTtl());
    }

    /**
     * 清除登录失败计数，通常在登录成功后调用
     *
     * @param accountType 账户类型
     * @param username    登录用户名
     * @param clientIp    客户端 IP 地址
     */
    public void clearFailures(AccountType accountType, String username, String clientIp) {
        redisHelper.delete(UserRedisConstants.loginFailKey(accountType, username, clientIp));
    }

    /**
     * 校验敏感操作（改密/换绑邮箱）当前密码校验是否未触发防爆破锁定
     */
    public void assertPasswordVerifyNotLocked(AccountType accountType, Long accountId) {
        assertKeyNotLocked(UserRedisConstants.passwordVerifyFailKey(accountType, accountId));
    }

    /**
     * 记录一次敏感操作当前密码校验失败
     */
    public void recordPasswordVerifyFailure(AccountType accountType, Long accountId) {
        redisHelper.increment(
                UserRedisConstants.passwordVerifyFailKey(accountType, accountId),
                1L,
                authProperties.loginLockTtl());
    }

    /**
     * 清除敏感操作当前密码校验失败计数
     */
    public void clearPasswordVerifyFailures(AccountType accountType, Long accountId) {
        redisHelper.delete(UserRedisConstants.passwordVerifyFailKey(accountType, accountId));
    }

    private void assertKeyNotLocked(String key) {
        String raw = redisHelper.template().opsForValue().get(key);
        if (StringUtils.hasText(raw)) {
            long attempts;
            try {
                attempts = Long.parseLong(raw);
            } catch (NumberFormatException ignored) {
                attempts = 0L;
            }
            if (attempts >= authProperties.loginMaxAttempts()) {
                throw new BusinessException(UserApiCode.LOGIN_ATTEMPTS_EXCEEDED);
            }
        }
    }
}