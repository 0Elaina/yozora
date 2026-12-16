package com.nep.yozora.file.job.config;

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
import com.nep.yozora.file.config.properties.FileJobProperties;
import com.nep.yozora.file.job.constants.FileJobMqConstants;

@Configuration
public class FileJobMqConfig {

    /**
     * 声明文件服务对应的死信交换机、死信队列及绑定关系
     *
     * @return 死信拓扑声明集合
     */
    @Bean
    Declarables fileServiceDeadLetter() {
        return MqQueueUtils.serviceDeadLetter(FileJobMqConstants.SERVICE_NAME);
    }

    /**
     * 声明文件异步任务工作交换机、视频 HLS 转码队列及路由绑定
     * 队列自动挂载服务级死信配置以承接消费失败的消息
     *
     * @return 工作队列拓扑声明集合
     */
    @Bean
    Declarables fileJobWorkTopology() {
        // 声明持久化直连工作交换机
        DirectExchange workExchange = ExchangeBuilder
                .directExchange(FileJobMqConstants.WORK_EXCHANGE)
                .durable(true)
                .build();
        // 声明带死信配置的持久化视频转码队列
        Queue videoHlsQueue = MqQueueUtils.durableWithDlx(
                FileJobMqConstants.SERVICE_NAME,
                FileJobMqConstants.VIDEO_HLS_QUEUE);
        // 将视频转码队列按指定路由键绑定到工作交换机
        Binding binding = BindingBuilder.bind(videoHlsQueue)
                .to(workExchange)
                .with(FileJobMqConstants.VIDEO_HLS_ROUTING_KEY);

        return new Declarables(workExchange, videoHlsQueue, binding);
    }

    /**
     * 声明文件领域事件持久化主题交换机
     *
     * @return 文件领域事件主题交换机
     */
    @Bean
    TopicExchange fileDomainEventExchange() {
        return ExchangeBuilder.topicExchange(FileEventConstants.EXCHANGE)
                .durable(true)
                .build();
    }

    /**
     * 创建视频 HLS 转码任务专用的 RabbitMQ 监听容器工厂
     * 继承 Spring Boot 公共监听容器配置（含消息转换器与消费重试策略），限制单消费者预取数为 1 并按配置固定并发度，消费拒绝后直接进入死信队列
     *
     * @param configurer        Spring Boot 监听容器工厂默认配置器
     * @param connectionFactory RabbitMQ 连接工厂
     * @param fileJobProperties 文件任务配置属性
     * @return 配置完成的监听容器工厂
     */
    @Bean(FileJobMqConstants.VIDEO_HLS_LISTENER_FACTORY)
    SimpleRabbitListenerContainerFactory videoHlsJobListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            ConnectionFactory connectionFactory,
            FileJobProperties fileJobProperties) {
        // 创建监听容器工厂并应用 Spring Boot 公共配置（含消息转换器、消费重试策略等）
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);

        // 每次仅预取一条消息，避免耗时转码任务导致消息在单个消费者积压
        factory.setPrefetchCount(1);

        // 按配置固定并发消费者数量以控制转码资源占用
        int concurrency = fileJobProperties.transcode().concurrency();
        factory.setConcurrentConsumers(concurrency);
        factory.setMaxConcurrentConsumers(concurrency);
        // 消费异常拒绝后不重新入队，交由死信队列处理
        factory.setDefaultRequeueRejected(false);

        return factory;
    }
}