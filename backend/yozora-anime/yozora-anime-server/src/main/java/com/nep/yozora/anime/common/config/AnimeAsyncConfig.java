package com.nep.yozora.anime.common.config;

import java.util.concurrent.Executor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 番剧服务异步任务执行器配置（对齐 SearchAsyncConfig 规范，单线程串行执行防外部源限流并支持优雅停机）
 */
@Configuration
public class AnimeAsyncConfig {

    public static final String SYNC_EXECUTOR = "animeSyncExecutor";

    @Bean(name = SYNC_EXECUTOR)
    Executor animeSyncExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(20);
        executor.setThreadNamePrefix("anime-sync-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
