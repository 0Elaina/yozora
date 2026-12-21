package com.nep.yozora.common.mq.utils;

import java.util.UUID;

import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.extern.slf4j.Slf4j;

/**
 * 领域事件发布公共工具（统一封装事务提交后触发与标准 AMQP 元数据投递）
 */
@Slf4j
public final class MqEventUtils {

    private MqEventUtils() {
    }

    /**
     * 若当前存在活跃事务则在事务提交后执行，否则立即执行
     *
     * @param action 待执行动作
     */
    public static void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
            return;
        }
        action.run();
    }

    /**
     * 静默发布领域事件（自动附带 messageId、type 与 CorrelationData，异常仅记录日志不中断主流程）
     *
     * @param rabbitTemplate RabbitTemplate 实例
     * @param exchange       交换机名称
     * @param routingKey     路由键
     * @param eventType      事件类型标识
     * @param payload        事件载荷
     */
    public static void publishQuietly(
            RabbitTemplate rabbitTemplate,
            String exchange,
            String routingKey,
            String eventType,
            Object payload) {
        String messageId = UUID.randomUUID().toString();
        try {
            rabbitTemplate.convertAndSend(
                    exchange,
                    routingKey,
                    payload,
                    message -> {
                        message.getMessageProperties().setMessageId(messageId);
                        message.getMessageProperties().setType(eventType);
                        return message;
                    },
                    new CorrelationData(messageId));
        } catch (RuntimeException ex) {
            log.error("发布领域事件失败: exchange={}, routingKey={}, eventType={}, messageId={}",
                    exchange, routingKey, eventType, messageId, ex);
        }
    }
}
