package com.nep.yozora.common.outbox.model;

import java.time.OffsetDateTime;

/**
 * 持久化 Outbox 事件记录
 */
public record OutboxEvent(
        Long id,
        String exchange,
        String routingKey,
        String eventType,
        String payloadJson,
        String requestId,
        OutboxStatus status,
        int retryCount,
        OffsetDateTime nextRetryAt,
        String lastError,
        OffsetDateTime sentAt,
        OffsetDateTime createdAt) {
}
