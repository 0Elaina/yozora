package com.nep.yozora.common.redis.properties;

import java.time.Duration;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "yozora.cache")
public record YozoraCacheProperties(
        Map<String, Duration> ttl) {

    public YozoraCacheProperties {
        ttl = ttl == null ? Map.of() : Map.copyOf(ttl);
    }
}
