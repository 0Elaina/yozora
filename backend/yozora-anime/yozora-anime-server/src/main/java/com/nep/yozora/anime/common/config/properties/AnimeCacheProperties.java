package com.nep.yozora.anime.common.config.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 番剧服务缓存过期时间配置
 */
@ConfigurationProperties(prefix = "yozora.anime.cache")
public record AnimeCacheProperties(
        Duration taxonomyTtl,
        Duration calendarTtl,
        Duration detailTtl) {

    public AnimeCacheProperties {
        if (taxonomyTtl == null || !taxonomyTtl.isPositive()) {
            taxonomyTtl = Duration.ofMinutes(30);
        }
        if (calendarTtl == null || !calendarTtl.isPositive()) {
            calendarTtl = Duration.ofMinutes(30);
        }
        if (detailTtl == null || !detailTtl.isPositive()) {
            detailTtl = Duration.ofMinutes(15);
        }
    }
}
