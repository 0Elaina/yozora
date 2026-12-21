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

    public static final int MIN_LIMIT = 1;
    public static final int MAX_LIMIT = 100;

    public int resolvedMaxLimit() {
        return Math.clamp(maxLimit, MIN_LIMIT, MAX_LIMIT);
    }

    public int resolvedDefaultLimit() {
        return Math.clamp(defaultLimit, MIN_LIMIT, resolvedMaxLimit());
    }
}
