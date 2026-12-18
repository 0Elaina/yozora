package com.nep.yozora.anime.common.config.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 番剧分集视频滞留对账与冷却期清理配置
 */
@Validated
@ConfigurationProperties(prefix = "yozora.anime.video")
public record AnimeVideoProperties(
        @NotNull @Valid Sync sync,
        @NotNull @Valid Cleanup cleanup) {

    public record Sync(
            @NotNull Boolean enabled,
            @NotBlank String cron,
            @NotNull Duration processingSyncTimeout,
            @NotNull @Min(1) @Max(200) Integer batchSize) {

        public Sync {
            if (processingSyncTimeout != null && !processingSyncTimeout.isPositive()) {
                throw new IllegalArgumentException("转码滞留对账超时时间必须大于 0");
            }
        }
    }

    public record Cleanup(
            @NotNull Boolean enabled,
            @NotBlank String cron,
            @NotNull Duration replaceGracePeriod,
            @NotNull Duration failedRetentionPeriod,
            @NotNull @Min(1) @Max(200) Integer batchSize) {

        public Cleanup {
            if (replaceGracePeriod != null && !replaceGracePeriod.isPositive()) {
                throw new IllegalArgumentException("淘汰视频冷却期必须大于 0");
            }
            if (failedRetentionPeriod != null && !failedRetentionPeriod.isPositive()) {
                throw new IllegalArgumentException("失败视频保留期必须大于 0");
            }
        }
    }
}
