package com.nep.yozora.search.anime.support;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.redis.helper.DistributedLockHelper;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.common.constants.SearchRedisConstants;
import com.nep.yozora.search.config.properties.SearchIndexProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 番剧 ES 索引写入分布式串行协调器（基于 Redisson 公平锁与看门狗自动续期）
 * 同步 HTTP 入口采用有界等待防止请求挂死；MQ 消费者与异步重建切换临界区采用可中断阻塞等待，
 * 避免正常锁竞争导致增量消息误入死信队列或重建中断
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnimeIndexWriteCoordinator {

    private final RedissonClient redissonClient;
    private final SearchIndexProperties indexProperties;

    /**
     * 有界等待获取分布式写入锁（供同步 HTTP 接口与索引初始化调用）
     */
    public <T> T execute(Supplier<T> action) {
        RLock lock = redissonClient.getFairLock(SearchRedisConstants.ANIME_INDEX_WRITE_LOCK_KEY);
        Duration waitTimeout = indexProperties.resolvedWriteLockWaitTimeout();
        boolean acquired;
        try {
            acquired = lock.tryLock(waitTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "等待番剧搜索索引写入锁被中断，请稍后重试", ex);
        } catch (RuntimeException ex) {
            log.error("获取番剧搜索索引分布式写入锁失败: reason={}", ex.getMessage(), ex);
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "搜索索引写入协调服务暂不可用，请稍后重试", ex);
        }
        if (!acquired) {
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "番剧搜索索引写入繁忙，请稍后重试");
        }
        try {
            return action.get();
        } finally {
            DistributedLockHelper.unlockQuietly(lock, SearchRedisConstants.ANIME_INDEX_WRITE_LOCK_KEY);
        }
    }

    public void run(Runnable action) {
        execute(() -> {
            action.run();
            return null;
        });
    }

    /**
     * 可中断阻塞等待获取分布式写入锁（供 MQ 异步消费与全量重建最终切别名调用）
     */
    public <T> T executeInterruptibly(Supplier<T> action) {
        RLock lock = redissonClient.getFairLock(SearchRedisConstants.ANIME_INDEX_WRITE_LOCK_KEY);
        try {
            lock.lockInterruptibly();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "等待番剧搜索索引写入锁被中断", ex);
        } catch (RuntimeException ex) {
            log.error("获取番剧搜索索引分布式写入锁失败: reason={}", ex.getMessage(), ex);
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "搜索索引写入协调服务暂不可用，请稍后重试", ex);
        }
        try {
            return action.get();
        } finally {
            DistributedLockHelper.unlockQuietly(lock, SearchRedisConstants.ANIME_INDEX_WRITE_LOCK_KEY);
        }
    }

    public void runInterruptibly(Runnable action) {
        executeInterruptibly(() -> {
            action.run();
            return null;
        });
    }
}
