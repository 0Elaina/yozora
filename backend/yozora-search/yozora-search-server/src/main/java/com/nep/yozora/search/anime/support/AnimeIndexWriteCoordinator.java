package com.nep.yozora.search.anime.support;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.common.constants.SearchRedisConstants;
import com.nep.yozora.search.config.properties.SearchIndexProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 番剧 ES 索引写入分布式串行协调器（基于 Redisson 公平锁与看门狗自动续期）
 * 跨实例串行化别名初始化、元数据增量同步、互动统计局部同步及全量重建最终切换临界区，
 * 防止多节点并发读取快照后旧值覆盖新值或切换瞬间遗漏增量变更
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnimeIndexWriteCoordinator {

    private final RedissonClient redissonClient;
    private final SearchIndexProperties indexProperties;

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
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    public void run(Runnable action) {
        execute(() -> {
            action.run();
            return null;
        });
    }
}
