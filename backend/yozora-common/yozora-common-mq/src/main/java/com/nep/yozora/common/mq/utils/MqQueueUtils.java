package com.nep.yozora.common.mq.utils;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.mq.constants.MqDeadLetterConstants;

/**
 * MQ 队列工具类，提供死信队列命名、路由键生成及持久化队列构建能力
 */
public final class MqQueueUtils {

    private MqQueueUtils() {
    }

    /**
     * 生成指定服务的死信队列名称
     *
     * @param serviceName 服务名
     * @return 死信队列名称
     */
    public static String deadLetterQueueName(String serviceName) {
        return requireText(serviceName, "服务名") + MqDeadLetterConstants.DEAD_LETTER_QUEUE_SUFFIX;
    }

    /**
     * 生成死信路由键，格式为 服务名.队列名
     *
     * @param serviceName 服务名
     * @param queueName   业务队列名
     * @return 死信路由键
     */
    public static String deadLetterRoutingKey(String serviceName, String queueName) {
        return requireText(serviceName, "服务名") + "." + requireText(queueName, "队列名");
    }

    /**
     * 构建绑定公共死信交换机的持久化队列
     *
     * @param serviceName 服务名
     * @param queueName   业务队列名
     * @return 配置好死信参数的持久化队列
     */
    public static Queue durableWithDlx(String serviceName, String queueName) {
        String normalizedQueue = requireText(queueName, "队列名");
        return QueueBuilder.durable(normalizedQueue)
                .deadLetterExchange(MqDeadLetterConstants.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(deadLetterRoutingKey(serviceName, normalizedQueue))
                .build();
    }

    /**
     * 构建指定服务的死信队列及绑定声明
     *
     * @param serviceName 服务名
     * @return 包含死信队列与绑定关系的 Declarables 对象
     */
    public static Declarables serviceDeadLetter(String serviceName) {
        String normalizedService = requireText(serviceName, "服务名");
        Queue dlq = QueueBuilder.durable(deadLetterQueueName(normalizedService)).build();
        TopicExchange dlx = ExchangeBuilder.topicExchange(MqDeadLetterConstants.DEAD_LETTER_EXCHANGE)
                .durable(true)
                .build();

        // 使用通配符路由键接收该服务下所有队列的死信消息
        Binding binding = BindingBuilder.bind(dlq)
                .to(dlx)
                .with(normalizedService + ".#");

        return new Declarables(dlq, binding);
    }

    /**
     * 校验字符串非空并返回去除首尾空白后的结果
     *
     * @param value     待校验字符串
     * @param fieldName 字段名称，用于异常提示
     * @return 规范化后的非空字符串
     */
    private static String requireText(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException(fieldName + "不能为空");
        }
        return value.strip();
    }
}