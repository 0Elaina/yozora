package com.nep.yozora.file.api.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.PlatformTransactionManager;

import com.nep.yozora.common.outbox.autoconfigure.CommonOutboxAutoConfiguration;
import com.nep.yozora.common.outbox.service.OutboxPublisher;
import com.nep.yozora.file.api.helper.FileCleanupOutboxHelper;

/**
 * 文件清理 Outbox 公共助手自动配置
 * 仅在引入 yozora-common-outbox 且 OutboxPublisher 与事务管理器已注册时生效
 */
@AutoConfiguration(after = { CommonOutboxAutoConfiguration.class, TransactionAutoConfiguration.class })
@ConditionalOnClass({ OutboxPublisher.class, PlatformTransactionManager.class })
@ConditionalOnBean({ OutboxPublisher.class, PlatformTransactionManager.class })
public class FileCleanupOutboxAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    FileCleanupOutboxHelper fileCleanupOutboxHelper(
            OutboxPublisher outboxPublisher,
            PlatformTransactionManager transactionManager) {
        return new FileCleanupOutboxHelper(outboxPublisher, transactionManager);
    }
}
