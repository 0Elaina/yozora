package com.nep.yozora.interaction.watch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 观看进度配置属性
 */
@Validated
@ConfigurationProperties(prefix = "yozora.interaction.watch")
public record InteractionWatchProperties(
        @DefaultValue("90")
        @Min(1)
        @Max(100)
        int completionThresholdPercent) {
}
