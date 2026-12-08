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
        // 查询当前维度下的登录失败计数
        String raw = redisHelper.template().opsForValue().get(
                UserRedisConstants.loginFailKey(accountType, username, clientIp));

        long attempts;
        if (StringUtils.hasText(raw)) {
            try {
                attempts = Long.parseLong(raw);
            } catch (NumberFormatException ignored) {
                // 缓存值异常时兜底视为未失败，避免误锁正常请求
                attempts = 0L;
            }
            // 失败次数达到上限则拒绝登录
            if (attempts >= authProperties.loginMaxAttempts()) {
                throw new BusinessException(UserApiCode.LOGIN_ATTEMPTS_EXCEEDED);
            }
        }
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
}