package com.nep.yozora.common.outbox.autoconfigure;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.nep.yozora.common.mq.autoconfigure.CommonMqAutoConfiguration;
import com.nep.yozora.common.mybatis.autoconfigure.CommonMybatisAutoConfiguration;
import com.nep.yozora.common.outbox.properties.OutboxProperties;
import com.nep.yozora.common.outbox.repository.OutboxEventRepository;
import com.nep.yozora.common.outbox.service.OutboxPublisher;
import com.nep.yozora.common.outbox.service.OutboxRelay;
import com.nep.yozora.common.outbox.task.OutboxRelayTask;

import tools.jackson.databind.json.JsonMapper;

/**
 * 通用 Transactional Outbox 自动配置类
 * 仅在同时具备 JDBC、事务模板、RabbitMQ 与启用开关时装配
 */
@AutoConfiguration(after = { CommonMybatisAutoConfiguration.class, CommonMqAutoConfiguration.class })
@ConditionalOnClass({ JdbcTemplate.class, RabbitTemplate.class, JsonMapper.class })
@ConditionalOnBean({ JdbcTemplate.class, TransactionTemplate.class, RabbitTemplate.class, IdentifierGenerator.class,
        JsonMapper.class })
@ConditionalOnProperty(prefix = "yozora.outbox", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(OutboxProperties.class)
public class CommonOutboxAutoConfiguration {

    public static final String FAST_DISPATCH_EXECUTOR_BEAN = "yozoraOutboxFastDispatchExecutor";

    @Bean
    @ConditionalOnMissingBean
    OutboxEventRepository outboxEventRepository(JdbcTemplate jdbcTemplate) {
        return new OutboxEventRepository(jdbcTemplate);
    }

    @Bean(name = FAST_DISPATCH_EXECUTOR_BEAN, destroyMethod = "shutdown")
    @ConditionalOnMissingBean(name = FAST_DISPATCH_EXECUTOR_BEAN)
    ExecutorService yozoraOutboxFastDispatchExecutor() {
        AtomicInteger counter = new AtomicInteger(1);
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "yozora-outbox-fast-" + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
        return new ThreadPoolExecutor(
                2,
                2,
                60L,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(256),
                threadFactory,
                new ThreadPoolExecutor.DiscardPolicy());
    }

    @Bean
    @ConditionalOnMissingBean
    OutboxRelay outboxRelay(
            OutboxEventRepository repository,
            RabbitTemplate rabbitTemplate,
            TransactionTemplate transactionTemplate,
            @Qualifier(FAST_DISPATCH_EXECUTOR_BEAN) ExecutorService fastDispatchExecutor,
            OutboxProperties properties) {
        return new OutboxRelay(repository, rabbitTemplate, transactionTemplate, fastDispatchExecutor, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    OutboxPublisher outboxPublisher(
            OutboxEventRepository repository,
            OutboxRelay relay,
            IdentifierGenerator identifierGenerator,
            JsonMapper jsonMapper) {
        return new OutboxPublisher(repository, relay, identifierGenerator, jsonMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    OutboxRelayTask outboxRelayTask(OutboxRelay outboxRelay) {
        return new OutboxRelayTask(outboxRelay);
    }
}
