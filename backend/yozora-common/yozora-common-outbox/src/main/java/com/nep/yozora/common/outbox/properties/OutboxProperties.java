package com.nep.yozora.common.outbox.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 通用 Transactional Outbox 中继配置项
 */
@ConfigurationProperties(prefix = "yozora.outbox")
public record OutboxProperties(
        Boolean enabled,
        Duration pollInterval,
        Duration cleanupInterval,
        Duration leaseDuration,
        Duration confirmTimeout,
        Duration baseRetryDelay,
        Duration maxRetryDelay,
        Duration retentionPeriod,
        Integer batchSize,
        Integer alertRetryThreshold,
        Integer maxConsecutiveFailures,
        Integer maxErrorLength) {

    public OutboxProperties {
        enabled = enabled == null ? Boolean.TRUE : enabled;
        pollInterval = pollInterval == null ? Duration.ofSeconds(5) : pollInterval;
        cleanupInterval = cleanupInterval == null ? Duration.ofHours(1) : cleanupInterval;
        leaseDuration = leaseDuration == null ? Duration.ofSeconds(120) : leaseDuration;
        confirmTimeout = confirmTimeout == null ? Duration.ofSeconds(5) : confirmTimeout;
        baseRetryDelay = baseRetryDelay == null ? Duration.ofSeconds(5) : baseRetryDelay;
        maxRetryDelay = maxRetryDelay == null ? Duration.ofMinutes(15) : maxRetryDelay;
        retentionPeriod = retentionPeriod == null ? Duration.ofDays(7) : retentionPeriod;
        batchSize = batchSize == null ? 20 : batchSize;
        alertRetryThreshold = alertRetryThreshold == null ? 8 : alertRetryThreshold;
        maxConsecutiveFailures = maxConsecutiveFailures == null ? 3 : maxConsecutiveFailures;
        maxErrorLength = maxErrorLength == null ? 500 : maxErrorLength;

        if (!pollInterval.isPositive()) {
            throw new IllegalArgumentException("Outbox 轮询间隔必须大于 0");
        }
        if (!cleanupInterval.isPositive()) {
            throw new IllegalArgumentException("Outbox 清理间隔必须大于 0");
        }
        if (!leaseDuration.isPositive()) {
            throw new IllegalArgumentException("Outbox 投递租约时长必须大于 0");
        }
        if (!confirmTimeout.isPositive()) {
            throw new IllegalArgumentException("Outbox Broker 确认超时时间必须大于 0");
        }
        if (!baseRetryDelay.isPositive() || !maxRetryDelay.isPositive()) {
            throw new IllegalArgumentException("Outbox 重试退避时间必须大于 0");
        }
        if (!retentionPeriod.isPositive()) {
            throw new IllegalArgumentException("Outbox 已发事件保留时长必须大于 0");
        }
        if (batchSize <= 0) {
            throw new IllegalArgumentException("Outbox 单批处理条数必须大于 0");
        }
        if (alertRetryThreshold <= 0) {
            throw new IllegalArgumentException("Outbox 重试告警阈值必须大于 0");
        }
        if (maxConsecutiveFailures <= 0) {
            throw new IllegalArgumentException("Outbox 连续失败熔断阈值必须大于 0");
        }
        if (maxErrorLength <= 0) {
            throw new IllegalArgumentException("Outbox 错误摘要截断长度必须大于 0");
        }
    }
}
