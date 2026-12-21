package com.nep.yozora.search.anime.support;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 启动期番剧 ES 别名自动初始化器（ES 暂不可用时仅告警不阻塞应用启动）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnimeIndexInitializer implements ApplicationRunner {

    private final AnimeIndexManager animeIndexManager;

    @Override
    public void run(ApplicationArguments args) {
        try {
            animeIndexManager.ensureAliasReady();
        } catch (RuntimeException ex) {
            log.warn("启动阶段初始化番剧 ES 索引别名未就绪，将在首次同步或重建时重试: {}", ex.getMessage());
        }
    }
}
