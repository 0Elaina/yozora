package com.nep.yozora.common.outbox.service;

import java.time.OffsetDateTime;
import java.util.Objects;

import org.slf4j.MDC;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.nep.yozora.common.core.context.TraceHeaders;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.outbox.model.OutboxEvent;
import com.nep.yozora.common.outbox.model.OutboxStatus;
import com.nep.yozora.common.outbox.repository.OutboxEventRepository;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

/**
 * 通用 Transactional Outbox 事件发布器
 * 在当前数据库事务内原子落库事件，并在事务提交后异步触发一次即时快发
 */
@RequiredArgsConstructor
public class OutboxPublisher {

    private final OutboxEventRepository repository;
    private final OutboxRelay relay;
    private final IdentifierGenerator identifierGenerator;
    private final JsonMapper jsonMapper;

    /**
     * 在当前事务内持久化领域事件并注册提交后即时投递
     *
     * @param exchange   目标 RabbitMQ 交换机
     * @param routingKey 目标路由键
     * @param eventType  事件类型标识
     * @param payload    事件载荷对象
     * @return 生成的 Outbox 事件主键 ID
     */
    public long publish(String exchange, String routingKey, String eventType, Object payload) {
        if (!StringUtils.hasText(exchange) || !StringUtils.hasText(routingKey) || !StringUtils.hasText(eventType)) {
            throw new IllegalArgumentException("Outbox 事件的 exchange、routingKey 与 eventType 均不能为空");
        }
        Objects.requireNonNull(payload, "Outbox 事件载荷不能为空");

        OffsetDateTime now = TimeUtils.utcNow();
        long eventId = identifierGenerator.nextId(payload).longValue();
        String payloadJson = jsonMapper.writeValueAsString(payload);
        String requestId = MDC.get(TraceHeaders.MDC_KEY);

        OutboxEvent event = new OutboxEvent(
                eventId,
                exchange.strip(),
                routingKey.strip(),
                eventType.strip(),
                payloadJson,
                StringUtils.hasText(requestId) ? requestId : null,
                OutboxStatus.PENDING,
                0,
                now,
                null,
                null,
                now);
        repository.insert(event);

        // 事务提交后再投递至异步执行器，避免阻塞业务请求或读取未提交记录
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    relay.dispatchAsync(eventId);
                }
            });
        } else {
            relay.dispatchAsync(eventId);
        }
        return eventId;
    }
}
