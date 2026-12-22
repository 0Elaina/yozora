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

    private static final int AWAIT_TERMINATION_SECONDS = 15;

    @Bean(name = REINDEX_EXECUTOR)
    Executor searchReindexExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        // 禁止任务排队：单线程重建运行中时新提交立即拒绝，避免超时被拒的重复请求事后延迟执行
        executor.setQueueCapacity(0);
        executor.setThreadNamePrefix("search-reindex-");
        // 容器停机时立即中断长耗时重建并等待其执行清理收尾，避免阻塞停机或访问已销毁依赖
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.setAwaitTerminationSeconds(AWAIT_TERMINATION_SECONDS);
        executor.initialize();
        return executor;
    }
}
