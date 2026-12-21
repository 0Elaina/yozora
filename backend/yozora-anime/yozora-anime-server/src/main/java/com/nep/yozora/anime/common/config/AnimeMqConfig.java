package com.nep.yozora.anime.common.config;

import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.nep.yozora.anime.api.constants.AnimeEventConstants;
import com.nep.yozora.anime.common.constants.AnimeMqConstants;
import com.nep.yozora.common.mq.utils.MqQueueUtils;

/**
 * 番剧服务级 MQ 基础设施配置
 */
@Configuration
public class AnimeMqConfig {

    /**
     * 声明番剧服务死信队列及与公共死信交换机的绑定关系
     *
     * @return 服务死信拓扑声明集合
     */
    @Bean
    Declarables animeServiceDeadLetter() {
        return MqQueueUtils.serviceDeadLetter(AnimeMqConstants.SERVICE_NAME);
    }

    /**
     * 声明番剧服务对外领域事件主题交换机
     *
     * @return 持久化的领域事件交换机
     */
    @Bean
    TopicExchange animeEventsExchange() {
        return ExchangeBuilder.topicExchange(AnimeEventConstants.EXCHANGE)
                .durable(true)
                .build();
    }
}
