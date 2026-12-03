package com.nep.yozora.common.mq.model;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.utils.TimeUtils;

/**
 * 消息队列通用事件模型
 *
 * @param eventId   事件唯一标识
 * @param eventType 事件类型
 * @param occurredAt 事件发生时间，为空时默认取当前 UTC 时间
 * @param payload    事件载荷
 * @param <T>        载荷类型
 */
public record MqEvent<T>(
        String eventId,
        String eventType,
        OffsetDateTime occurredAt,
        T payload) {
    public MqEvent {
        // 校验必填字段并补全默认发生时间
        if (!StringUtils.hasText(eventId)) {
            throw new IllegalArgumentException("事件 ID 不能为空");
        }
        if (!StringUtils.hasText(eventType)) {
            throw new IllegalArgumentException("事件类型不能为空");
        }
        if (occurredAt == null) {
            occurredAt = TimeUtils.utcNow();
        }
        if (payload == null) {
            throw new IllegalArgumentException("事件载荷不能为空");
        }
    }

    /**
     * 创建事件实例并自动生成事件 ID
     *
     * @param eventType 事件类型
     * @param payload   事件载荷
     * @param <T>       载荷类型
     * @return 事件实例
     */
    public static <T> MqEvent<T> of(String eventType, T payload) {
        // 去除事件类型首尾空白字符
        String normalizedType = eventType == null ? null : eventType.strip();
        return new MqEvent<T>(
                UUID.randomUUID().toString(),
                normalizedType,
                TimeUtils.utcNow(),
                payload);
    }

    /**
     * 使用指定事件 ID 创建事件实例
     *
     * @param eventId   事件唯一标识
     * @param eventType 事件类型
     * @param payload   事件载荷
     * @param <T>       载荷类型
     * @return 事件实例
     */
    public static <T> MqEvent<T> of(String eventId, String eventType, T payload) {
        // 去除事件 ID 与事件类型首尾空白字符
        String normalizedId = eventId == null ? null : eventId.strip();
        String normalizedType = eventType == null ? null : eventType.strip();
        return new MqEvent<T>(
                normalizedId,
                normalizedType,
                TimeUtils.utcNow(),
                payload);
    }
}