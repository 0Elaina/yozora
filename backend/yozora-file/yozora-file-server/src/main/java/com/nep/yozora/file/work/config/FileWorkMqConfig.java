package com.nep.yozora.file.work.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.amqp.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.nep.yozora.common.mq.utils.MqQueueUtils;
import com.nep.yozora.file.api.constants.FileEventConstants;
import com.nep.yozora.file.config.properties.FileTranscodeProperties;
import com.nep.yozora.file.work.constants.FileWorkMqConstants;

/**
 * 文件服务异步工作消费与领域事件交换机拓扑配置
 */
@Configuration
public class FileWorkMqConfig {

    @Bean
    Declarables fileWorkDeadLetter() {
        return MqQueueUtils.serviceDeadLetter(FileWorkMqConstants.SERVICE_NAME);
    }

    @Bean
    Declarables fileWorkTopology() {
        DirectExchange workExchange = ExchangeBuilder
                .directExchange(FileEventConstants.WORK_EXCHANGE)
                .durable(true)
                .build();

        Queue videoTranscodeQueue = MqQueueUtils.durableWithDlx(
                FileWorkMqConstants.SERVICE_NAME,
                FileWorkMqConstants.VIDEO_TRANSCODE_QUEUE);
        Binding videoTranscodeBinding = BindingBuilder.bind(videoTranscodeQueue)
                .to(workExchange)
                .with(FileEventConstants.ROUTING_KEY_VIDEO_HLS_REQUEST);

        Queue mediaCleanupQueue = MqQueueUtils.durableWithDlx(
                FileWorkMqConstants.SERVICE_NAME,
                FileWorkMqConstants.MEDIA_CLEANUP_QUEUE);
        Binding mediaCleanupBinding = BindingBuilder.bind(mediaCleanupQueue)
                .to(workExchange)
                .with(FileEventConstants.ROUTING_KEY_MEDIA_CLEANUP_REQUEST);

        return new Declarables(
                workExchange,
                videoTranscodeQueue,
                videoTranscodeBinding,
                mediaCleanupQueue,
                mediaCleanupBinding);
    }

    @Bean
    TopicExchange fileEventExchange() {
        return ExchangeBuilder.topicExchange(FileEventConstants.EXCHANGE)
                .durable(true)
                .build();
    }

    /**
     * 视频转码专用监听容器工厂：限制单预取与受控并发度，避免长耗时 FFmpeg 任务积压或耗尽宿主机算力
     */
    @Bean(FileWorkMqConstants.VIDEO_TRANSCODE_LISTENER_FACTORY)
    SimpleRabbitListenerContainerFactory videoTranscodeListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            ConnectionFactory connectionFactory,
            FileTranscodeProperties transcodeProperties) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);

        factory.setPrefetchCount(1);
        int concurrency = transcodeProperties.concurrency();
        factory.setConcurrentConsumers(concurrency);
        factory.setMaxConcurrentConsumers(concurrency);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }
}
