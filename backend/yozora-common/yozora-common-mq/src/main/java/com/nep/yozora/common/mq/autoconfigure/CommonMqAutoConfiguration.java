package com.nep.yozora.common.mq.autoconfigure;

import java.util.Date;
import java.util.UUID;

import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInterceptor;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.AbstractRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.amqp.autoconfigure.RabbitTemplateCustomizer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.TraceHeaders;
import com.nep.yozora.common.mq.constants.MqDeadLetterConstants;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * 消息队列自动配置类，在 Jackson 自动配置之后、RabbitMQ 自动配置之前生效
 * 仅在类路径存在 RabbitTemplate、JacksonJsonMessageConverter 与 JsonMapper 时加载
 */
@Slf4j
@AutoConfiguration(after = JacksonAutoConfiguration.class, before = RabbitAutoConfiguration.class)
@ConditionalOnClass({ RabbitTemplate.class, JacksonJsonMessageConverter.class, JsonMapper.class })
public class CommonMqAutoConfiguration {

    /**
     * 注册基于 Jackson 的 JSON 消息转换器
     *
     * @param jsonMapper JSON 映射器
     * @return 消息转换器实例
     */
    @Bean
    @ConditionalOnMissingBean(MessageConverter.class)
    @ConditionalOnBean(JsonMapper.class)
    MessageConverter jacksonJsonMessageConverter(JsonMapper jsonMapper) {
        // 复用全局 JsonMapper 构建默认消息转换器
        return new JacksonJsonMessageConverter(jsonMapper);
    }

    /**
     * 注册全局公共死信主题交换机
     *
     * @return 持久化的死信主题交换机实例
     */
    @Bean
    @ConditionalOnMissingBean(name = "yozoraDeadLetterExchange")
    TopicExchange yozoraDeadLetterExchange() {
        return ExchangeBuilder.topicExchange(MqDeadLetterConstants.DEAD_LETTER_EXCHANGE)
                .durable(true)
                .build();
    }

    /**
     * 注册 RabbitTemplate 定制器，统一配置发布确认、路由退回日志与链路追踪头透传
     *
     * @return RabbitTemplate 定制器
     */
    @Bean
    RabbitTemplateCustomizer yozoraRabbitTemplateCustomizer() {
        return rabbitTemplate -> {
            // 配置发布确认回调，记录未被 Broker 确认的消息
            rabbitTemplate.setConfirmCallback((correlationData, ack, cause) -> {
                if (!ack) {
                    String correlationId = correlationData != null ? correlationData.getId() : null;
                    log.error("RabbitMQ 消息发布未确认: correlationId={}, cause={}", correlationId, cause);
                }
            });
            // 配置消息退回回调，记录无法路由到队列的消息
            rabbitTemplate.setReturnsCallback(
                    returned -> log.error("RabbitMQ 消息路由失败被退回: exchange={}, routingKey={}, replyCode={}, replyText={}",
                            returned.getExchange(), returned.getRoutingKey(), returned.getReplyCode(),
                            returned.getReplyText()));
            // 发送前自动补齐 AMQP 原生元数据并透传请求 ID 链路头
            rabbitTemplate.addBeforePublishPostProcessors(message -> {
                var props = message.getMessageProperties();
                if (!StringUtils.hasText(props.getMessageId())) {
                    props.setMessageId(UUID.randomUUID().toString());
                }
                if (props.getTimestamp() == null) {
                    props.setTimestamp(new Date());
                }
                String requestId = MDC.get(TraceHeaders.MDC_KEY);
                if (StringUtils.hasText(requestId)) {
                    props.setHeader(TraceHeaders.REQUEST_ID, requestId);
                }
                return message;
            });
        };
    }

    /**
     * 注册 RabbitListener 容器工厂后置处理器，将请求 ID 拦截器注入到拦截链首位
     *
     * @return Bean 后置处理器实例
     */
    @Bean
    static BeanPostProcessor rabbitListenerRequestIdBeanPostProcessor() {
        return new BeanPostProcessor() {

            @Override
            public @Nullable Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof AbstractRabbitListenerContainerFactory<?> factory) {
                    MethodInterceptor requestIdAdvice = createRequestIdAdvice();
                    Advice[] existing = factory.getAdviceChain();

                    // 无已有拦截器时直接设置，否则将请求 ID 拦截器置顶合并，确保最先执行
                    if (existing == null || existing.length == 0) {
                        factory.setAdviceChain(requestIdAdvice);
                    } else {
                        Advice[] merged = new Advice[existing.length + 1];
                        merged[0] = requestIdAdvice;
                        System.arraycopy(existing, 0, merged, 1, existing.length);
                        factory.setAdviceChain(merged);
                    }
                }
                return bean;
            }
        };
    }

    /**
     * 创建请求 ID 链路追踪拦截器，在消费消息前从消息头提取请求 ID 并写入 MDC
     *
     * @return 方法拦截器实例
     */
    private static MethodInterceptor createRequestIdAdvice() {
        return invocation -> {
            // 备份当前线程原有的 MDC 上下文
            String previous = MDC.get(TraceHeaders.MDC_KEY);

            // 从调用参数中查找 AMQP 消息并提取请求 ID 头
            String rawRequestId = null;
            for (Object arg : invocation.getArguments()) {
                if (arg instanceof Message message) {
                    Object headerValue = message.getMessageProperties().getHeader(TraceHeaders.REQUEST_ID);
                    rawRequestId = headerValue != null ? String.valueOf(headerValue) : null;
                    break;
                }
            }

            // 规范化或生成新的请求 ID 并写入 MDC
            MDC.put(TraceHeaders.MDC_KEY, TraceHeaders.normalizeOrGenerate(rawRequestId));

            try {
                return invocation.proceed();
            } finally {
                // 消费结束后恢复或清理 MDC，防止线程复用导致上下文污染
                if (previous != null) {
                    MDC.put(TraceHeaders.MDC_KEY, previous);
                } else {
                    MDC.remove(TraceHeaders.MDC_KEY);
                }
            }
        };
    }
}