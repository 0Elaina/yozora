package com.nep.yozora.common.outbox.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

import com.nep.yozora.common.mq.autoconfigure.CommonMqAutoConfiguration;
import com.nep.yozora.common.mybatis.autoconfigure.CommonMybatisAutoConfiguration;
import com.nep.yozora.common.outbox.service.OutboxPublisher;
import com.nep.yozora.common.outbox.service.OutboxRelay;
import com.nep.yozora.common.outbox.task.OutboxRelayTask;

/**
 * 验证 Spring Boot 4 自动配置顺序下 CommonOutboxAutoConfiguration 能够可靠装配全部核心 Bean
 */
class CommonOutboxAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    CommonOutboxAutoConfiguration.class,
                    CommonMqAutoConfiguration.class,
                    CommonMybatisAutoConfiguration.class,
                    RabbitAutoConfiguration.class,
                    JdbcTemplateAutoConfiguration.class,
                    TransactionAutoConfiguration.class,
                    JacksonAutoConfiguration.class))
            .withPropertyValues(
                    "yozora.mybatis.worker-id=1",
                    "yozora.mybatis.datacenter-id=1",
                    "yozora.mybatis.max-page-size=200")
            .withBean(DataSource.class, () -> mock(DataSource.class))
            .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(mock(DataSource.class)))
            .withBean(ConnectionFactory.class, () -> mock(ConnectionFactory.class));

    @Test
    void registersOutboxBeansAfterJdbcTransactionAndRabbitAutoConfigurations() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(OutboxPublisher.class);
            assertThat(context).hasSingleBean(OutboxRelay.class);
            assertThat(context).hasSingleBean(OutboxRelayTask.class);
        });
    }

    @Test
    void backsOffWhenDisabledByProperty() {
        contextRunner
                .withPropertyValues("yozora.outbox.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(OutboxPublisher.class);
                    assertThat(context).doesNotHaveBean(OutboxRelay.class);
                });
    }
}
