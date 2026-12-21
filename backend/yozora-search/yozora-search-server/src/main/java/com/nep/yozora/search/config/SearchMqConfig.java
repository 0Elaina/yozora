package com.nep.yozora.search.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.nep.yozora.anime.api.constants.AnimeEventConstants;
import com.nep.yozora.common.mq.utils.MqQueueUtils;
import com.nep.yozora.interaction.api.constants.InteractionEventConstants;
import com.nep.yozora.search.common.constants.SearchMqConstants;

/**
 * 搜索服务 MQ 拓扑配置（死信队列与上游事件订阅绑定）
 */
@Configuration
public class SearchMqConfig {

    @Bean
    Declarables searchServiceDeadLetter() {
        return MqQueueUtils.serviceDeadLetter(SearchMqConstants.SERVICE_NAME);
    }

    @Bean
    Declarables animeSyncBindings() {
        TopicExchange animeExchange = ExchangeBuilder.topicExchange(AnimeEventConstants.EXCHANGE)
                .durable(true)
                .build();
        Queue queue = MqQueueUtils.durableWithDlx(SearchMqConstants.SERVICE_NAME, SearchMqConstants.ANIME_SYNC_QUEUE);
        Binding binding = BindingBuilder.bind(queue)
                .to(animeExchange)
                .with(AnimeEventConstants.ROUTING_KEY_ANIME_CHANGED);
        return new Declarables(animeExchange, queue, binding);
    }

    @Bean
    Declarables interactionStatsSyncBindings() {
        TopicExchange interactionExchange = ExchangeBuilder.topicExchange(InteractionEventConstants.EXCHANGE)
                .durable(true)
                .build();
        Queue queue = MqQueueUtils.durableWithDlx(
                SearchMqConstants.SERVICE_NAME, SearchMqConstants.INTERACTION_STATS_SYNC_QUEUE);
        Binding binding = BindingBuilder.bind(queue)
                .to(interactionExchange)
                .with(InteractionEventConstants.ROUTING_KEY_ANIME_STATS_CHANGED);
        return new Declarables(interactionExchange, queue, binding);
    }
}
