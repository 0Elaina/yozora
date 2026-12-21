package com.nep.yozora.search.config.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 番剧多维度排行榜缓存与条数限制配置属性
 */
@ConfigurationProperties(prefix = "yozora.search.ranking")
public record SearchRankingProperties(
        @DefaultValue("5m") Duration cacheTtl,
        @DefaultValue("1m") Duration emptyCacheTtl,
        @DefaultValue("30d") Duration versionTtl,
        @DefaultValue("100") int maxLimit,
        @DefaultValue("20") int defaultLimit) {

    public int resolvedMaxLimit() {
        return Math.clamp(maxLimit, 1, 200);
    }

    public int resolvedDefaultLimit() {
        return Math.clamp(defaultLimit, 1, resolvedMaxLimit());
    }
}
