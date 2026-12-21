package com.nep.yozora.anime.common.config.properties;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;

/**
 * 番剧外部源拉取与增量同步配置属性
 */
@ConfigurationProperties(prefix = "yozora.anime.sync")
public record AnimeSyncProperties(
        @DefaultValue Bangumi bangumi,
        @DefaultValue Scheduled scheduled,
        @DefaultValue("2000") int maxEpisodesPerAnime,
        @DefaultValue("200") int previewMaxEpisodes,
        @DefaultValue("8") int maxAutoCreateTags,
        @DefaultValue("400ms") Duration requestInterval,
        @DefaultValue("tv") String defaultCategoryCode,
        Map<String, String> platformCategoryMap) {

    public AnimeSyncProperties {
        bangumi = bangumi != null ? bangumi : new Bangumi(null, null, null, null, null, null, null);
        scheduled = scheduled != null ? scheduled : new Scheduled(true, "0 0 4 * * ?", 30, Duration.ofMinutes(30));
        maxEpisodesPerAnime = Math.clamp(maxEpisodesPerAnime, 10, 5000);
        previewMaxEpisodes = Math.clamp(previewMaxEpisodes, 10, 500);
        maxAutoCreateTags = Math.clamp(maxAutoCreateTags, 1, 20);
        requestInterval = requestInterval != null && requestInterval.isPositive()
                ? requestInterval
                : Duration.ofMillis(400);
        defaultCategoryCode = StringUtils.hasText(defaultCategoryCode)
                ? defaultCategoryCode.strip().toLowerCase(Locale.ROOT)
                : "tv";
        Map<String, String> defaults = new LinkedHashMap<>();
        defaults.put("tv", "tv");
        defaults.put("剧场版", "movie");
        defaults.put("ova", "ova");
        defaults.put("web", "web");
        if (platformCategoryMap != null) {
            platformCategoryMap.forEach((k, v) -> {
                if (StringUtils.hasText(k) && StringUtils.hasText(v)) {
                    defaults.put(k.strip().toLowerCase(Locale.ROOT), v.strip().toLowerCase(Locale.ROOT));
                }
            });
        }
        platformCategoryMap = Map.copyOf(defaults);
    }

    public String resolveCategoryCode(String platform) {
        if (StringUtils.hasText(platform)) {
            String mapped = platformCategoryMap.get(platform.strip().toLowerCase(Locale.ROOT));
            if (StringUtils.hasText(mapped)) {
                return mapped;
            }
        }
        return defaultCategoryCode;
    }

    public record Bangumi(
            @DefaultValue("https://api.bgm.tv") String baseUrl,
            @DefaultValue("yozora/1.0 (https://github.com/0Elaina/yozora)") String userAgent,
            String accessToken,
            @DefaultValue("5s") Duration connectTimeout,
            @DefaultValue("15s") Duration readTimeout,
            String proxyHost,
            Integer proxyPort) {

        public Bangumi {
            baseUrl = StringUtils.hasText(baseUrl)
                    ? baseUrl.strip().replaceAll("/+$", "")
                    : "https://api.bgm.tv";
            userAgent = StringUtils.hasText(userAgent)
                    ? userAgent.strip()
                    : "yozora/1.0 (https://github.com/0Elaina/yozora)";
            accessToken = StringUtils.hasText(accessToken) ? accessToken.strip() : null;
            connectTimeout = connectTimeout != null && connectTimeout.isPositive()
                    ? connectTimeout
                    : Duration.ofSeconds(5);
            readTimeout = readTimeout != null && readTimeout.isPositive()
                    ? readTimeout
                    : Duration.ofSeconds(15);
        }

        public boolean hasProxy() {
            return StringUtils.hasText(proxyHost) && proxyPort != null && proxyPort > 0 && proxyPort <= 65535;
        }
    }

    public record Scheduled(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("0 0 4 * * ?") String cron,
            @DefaultValue("30") int batchSize,
            @DefaultValue("30m") Duration lockTtl) {

        public Scheduled {
            cron = StringUtils.hasText(cron) ? cron.strip() : "0 0 4 * * ?";
            batchSize = Math.clamp(batchSize, 1, 50);
            lockTtl = lockTtl != null && lockTtl.isPositive() ? lockTtl : Duration.ofMinutes(30);
        }
    }
}
