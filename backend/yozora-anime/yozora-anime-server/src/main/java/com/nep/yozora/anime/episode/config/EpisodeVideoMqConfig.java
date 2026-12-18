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

    /**
     * 声明订阅文件服务视频 HLS 转码完成事件的队列与路由绑定
     *
     * @return 分集视频事件拓扑声明集合
     */
    @Bean
    Declarables episodeVideoFileJobTopology() {
        TopicExchange fileEventExchange = ExchangeBuilder.topicExchange(FileEventConstants.EXCHANGE)
                .durable(true)
                .build();

        Queue queue = MqQueueUtils.durableWithDlx(AnimeMqConstants.SERVICE_NAME,
                EpisodeVideoConstants.FILE_JOB_FINISHED_QUEUE);

        Binding binding = BindingBuilder.bind(queue)
                .to(fileEventExchange)
                .with(FileEventConstants.ROUTING_KEY_VIDEO_HLS_ALL);

        return new Declarables(fileEventExchange, queue, binding);
    }
}
