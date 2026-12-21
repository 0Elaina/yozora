package com.nep.yozora.interaction.common.config;

import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.nep.yozora.interaction.api.constants.InteractionEventConstants;

/**
 * 互动服务级 MQ 基础设施配置
 */
@Configuration
public class InteractionMqConfig {

    /**
     * 声明互动服务对外领域事件主题交换机
     *
     * @return 持久化的领域事件交换机
     */
    @Bean
    TopicExchange interactionEventsExchange() {
        return ExchangeBuilder.topicExchange(InteractionEventConstants.EXCHANGE)
                .durable(true)
                .build();
    }
}
