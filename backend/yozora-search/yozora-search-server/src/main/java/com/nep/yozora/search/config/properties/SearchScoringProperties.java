package com.nep.yozora.search.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 番剧综合热度与评分排序阈值配置属性
 */
@ConfigurationProperties(prefix = "yozora.search.scoring")
public record SearchScoringProperties(
        @DefaultValue("5.0") double favoriteWeight,
        @DefaultValue("3.0") double ratingCountWeight,
        @DefaultValue("2.0") double commentCountWeight,
        @DefaultValue("0.5") double danmakuWeight,
        @DefaultValue("3") int minRatingCount) {

    public int resolvedMinRatingCount() {
        return Math.max(1, minRatingCount);
    }
}
