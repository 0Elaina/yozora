package com.nep.yozora.common.mq.autoconfigure;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.Bean;

import tools.jackson.databind.json.JsonMapper;

/**
 * 消息队列自动配置类，在 Jackson 自动配置之后、RabbitMQ 自动配置之前生效
 * 仅在类路径存在 RabbitTemplate、JacksonJsonMessageConverter 与 JsonMapper 时加载
 */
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
}