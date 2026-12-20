package com.nep.yozora.interaction.danmaku.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 弹幕子域配置属性
 */
@Validated
@ConfigurationProperties(prefix = "yozora.interaction.danmaku")
public record InteractionDanmakuProperties(
        @DefaultValue("3000")
        @Min(1)
        @Max(20000)
        int maxFetchSize) {
}
