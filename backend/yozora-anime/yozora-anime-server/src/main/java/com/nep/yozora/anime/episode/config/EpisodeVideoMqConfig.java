package com.nep.yozora.anime.episode.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.nep.yozora.anime.common.constants.AnimeMqConstants;
import com.nep.yozora.anime.episode.constants.EpisodeVideoConstants;
import com.nep.yozora.common.mq.utils.MqQueueUtils;
import com.nep.yozora.file.api.constants.FileEventConstants;

/**
 * 分集视频转码事件订阅 MQ 拓扑配置
 */
@Configuration
public class EpisodeVideoMqConfig {

    @Bean
    Declarables episodeVideoTranscodeTopology() {
        TopicExchange fileEventExchange = ExchangeBuilder.topicExchange(FileEventConstants.EXCHANGE)
                .durable(true)
                .build();

        Queue queue = MqQueueUtils.durableWithDlx(
                AnimeMqConstants.SERVICE_NAME,
                EpisodeVideoConstants.VIDEO_TRANSCODE_FINISHED_QUEUE);

        Binding binding = BindingBuilder.bind(queue)
                .to(fileEventExchange)
                .with(FileEventConstants.ROUTING_KEY_VIDEO_TRANSCODE_ALL);

        return new Declarables(fileEventExchange, queue, binding);
    }
}
