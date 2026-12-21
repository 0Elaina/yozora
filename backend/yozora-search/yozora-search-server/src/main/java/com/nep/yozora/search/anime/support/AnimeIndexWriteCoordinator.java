package com.nep.yozora.search.anime.support;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

/**
 * 番剧 ES 索引写入串行协调器
 * 统一串行化别名初始化、元数据增量同步、互动统计局部同步及全量重建最终切换临界区，
 * 防止并发读取快照后旧值覆盖新值或切换瞬间遗漏增量变更
 */
@Component
public class AnimeIndexWriteCoordinator {

    private final ReentrantLock lock = new ReentrantLock(true);

    public <T> T execute(Supplier<T> action) {
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    public void run(Runnable action) {
        lock.lock();
        try {
            action.run();
        } finally {
            lock.unlock();
        }
    }
}
