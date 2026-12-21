package com.nep.yozora.search.config.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 搜索索引与全量重建相关配置属性
 */
@ConfigurationProperties(prefix = "yozora.search.index")
public record SearchIndexProperties(
        @DefaultValue("yozora_animes") String animeAlias,
        @DefaultValue("100") int scanBatchSize,
        @DefaultValue("30m") Duration reindexLockTtl,
        @DefaultValue("7d") Duration reindexStatusTtl,
        @DefaultValue("1h") Duration windowBufferTtl) {

    public int resolvedScanBatchSize() {
        return Math.clamp(scanBatchSize, 10, 200);
    }
}
