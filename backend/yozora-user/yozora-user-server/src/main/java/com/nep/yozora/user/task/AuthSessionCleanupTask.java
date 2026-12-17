package com.nep.yozora.user.task;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.common.redis.helper.RedisHelper;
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
    private final RedisHelper redisHelper;
    private final AuthProperties authProperties;

    /**
     * 定时执行过期认证会话的分批物理清理，通过分布式锁防止多实例并发重复执行
     */
    @Scheduled(cron = "${yozora.auth.session-cleanup.cron}")
    public void cleanup() {
        // 获取会话清理配置并校验单批清理上限
        AuthProperties.SessionCleanup cleanup = authProperties.sessionCleanup();
        if (cleanup.batchSize() <= 0) {
            return;
        }

        // 构造分布式锁键与当前执行实例的唯一锁值
        String lockKey = UserRedisConstants.sessionCleanupLockKey();
        String lockValue = UUID.randomUUID().toString();

        // 尝试抢占分布式锁并在清理完成后释放
        if (redisHelper.setIfAbsent(lockKey, lockValue, cleanup.lockTtl())) {
            try {
                // 计算过期会话的物理清理截止时间并构造查询条件
                OffsetDateTime deadline = TimeUtils.utcNow().minus(cleanup.retention());
                LambdaQueryWrapper<AuthSession> wrapper = new LambdaQueryWrapper<AuthSession>()
                        .select(AuthSession::getId)
                        .lt(AuthSession::getExpiresAt, deadline)
                        .orderByAsc(AuthSession::getExpiresAt);

                int totalDeleted = 0;
                int batchSize = cleanup.batchSize();

                // 按批次限制循环查询并删除过期会话，避免单次大事务阻塞数据库
                for (int i = 0; i < 20; i++) {
                    List<AuthSession> sessions = PageUtils.selectLimit(authSessionMapper, wrapper, batchSize);
                    if (sessions.isEmpty()) {
                        break;
                    }

                    // 提取会话主键列表执行批量物理删除并累计删除条数
                    List<Long> ids = sessions.stream().map(AuthSession::getId).toList();
                    int deleted = authSessionMapper.deleteByIds(ids);
                    totalDeleted += deleted;
                    if (deleted == 0) {
                        break;
                    }
                }

                // 存在清理记录时输出汇总日志
                if (totalDeleted > 0) {
                    log.info("已物理清理过期认证会话: deleted={}, deadline={}", totalDeleted, deadline);
                }
            } finally {
                // 仅在锁值匹配时原子释放分布式锁
                redisHelper.deleteIfEquals(lockKey, lockValue);
            }
        }
    }
}