package com.nep.yozora.search.config;

import java.util.concurrent.Executor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 搜索服务异步重建执行器配置（单线程顺序执行，避免并发重建抢占资源）
 */
@Configuration
public class SearchAsyncConfig {

    public static final String REINDEX_EXECUTOR = "searchReindexExecutor";

    @Bean(name = REINDEX_EXECUTOR)
    Executor searchReindexExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(2);
        executor.setThreadNamePrefix("search-reindex-");
        executor.initialize();
        return executor;
    }
}
