package com.nep.yozora.common.redis.helper;

import java.util.concurrent.TimeUnit;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 基于 Redisson RLock 的分布式互斥锁辅助类（默认启用看门狗自动续期）
 */
@Slf4j
@RequiredArgsConstructor
public class DistributedLockHelper {

    private final RedissonClient redissonClient;

    /**
     * 非阻塞尝试获取分布式锁并执行任务（适用于定时调度与幂等清理任务）
     * 未抢到锁或等待被中断时立即返回 false，不阻塞调度线程
     *
     * @param lockKey 分布式锁键（须遵循 yozora:<domain>:* 命名规范）
     * @param action  抢锁成功后执行的业务逻辑
     * @return true 表示成功获取锁并执行完成，false 表示锁已被其他节点或线程占用
     */
    public boolean tryRun(String lockKey, Runnable action) {
        RLock lock = redissonClient.getLock(lockKey);
        boolean locked;
        try {
            locked = lock.tryLock(0, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("尝试获取分布式锁被中断: key={}", lockKey);
            return false;
        }
        if (!locked) {
            return false;
        }
        try {
            action.run();
            return true;
        } finally {
            unlockQuietly(lock, lockKey);
        }
    }

    /**
     * 安全释放已获取的 Redisson 锁
     * 直接调用原生 unlock()，避免前置 isHeldByCurrentThread() 远程校验因网络抖动跳过释放导致看门狗持续续期
     */
    public static void unlockQuietly(RLock lock, String lockKey) {
        if (lock == null) {
            return;
        }
        try {
            lock.unlock();
        } catch (IllegalMonitorStateException ex) {
            log.warn("释放分布式锁时已失去持有权（锁可能已过期或释放）: key={}", lockKey);
        } catch (RuntimeException ex) {
            log.warn("释放分布式锁异常: key={}, reason={}", lockKey, ex.getMessage());
        }
    }
}
