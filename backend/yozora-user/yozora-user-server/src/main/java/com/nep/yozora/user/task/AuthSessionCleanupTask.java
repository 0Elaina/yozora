package com.nep.yozora.user.task;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.common.redis.helper.DistributedLockHelper;
import com.nep.yozora.user.config.properties.AuthProperties;
import com.nep.yozora.user.constants.UserRedisConstants;
import com.nep.yozora.user.mapper.AuthSessionMapper;
import com.nep.yozora.user.model.entity.AuthSession;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "yozora.auth.session-cleanup", name = "enabled", havingValue = "true")
public class AuthSessionCleanupTask {
    private final AuthSessionMapper authSessionMapper;
    private final DistributedLockHelper distributedLockHelper;
    private final AuthProperties authProperties;

    /**
     * 定时执行过期认证会话的分批物理清理，通过 Redisson 分布式锁防止多实例并发重复执行
     */
    @Scheduled(cron = "${yozora.auth.session-cleanup.cron}")
    public void cleanup() {
        AuthProperties.SessionCleanup cleanup = authProperties.sessionCleanup();
        if (cleanup.batchSize() <= 0) {
            return;
        }
        distributedLockHelper.tryRun(UserRedisConstants.sessionCleanupLockKey(), () -> executeCleanup(cleanup));
    }

    private void executeCleanup(AuthProperties.SessionCleanup cleanup) {
        OffsetDateTime deadline = TimeUtils.utcNow().minus(cleanup.retention());
        LambdaQueryWrapper<AuthSession> wrapper = new LambdaQueryWrapper<AuthSession>()
                .select(AuthSession::getId)
                .lt(AuthSession::getExpiresAt, deadline)
                .orderByAsc(AuthSession::getExpiresAt);

        int totalDeleted = 0;
        int batchSize = cleanup.batchSize();
        for (int i = 0; i < 20; i++) {
            List<AuthSession> sessions = PageUtils.selectLimit(authSessionMapper, wrapper, batchSize);
            if (sessions.isEmpty()) {
                break;
            }
            List<Long> ids = sessions.stream().map(AuthSession::getId).toList();
            int deleted = authSessionMapper.deleteByIds(ids);
            totalDeleted += deleted;
            if (deleted == 0) {
                break;
            }
        }
        if (totalDeleted > 0) {
            log.info("已物理清理过期认证会话: deleted={}, deadline={}", totalDeleted, deadline);
        }
    }
}