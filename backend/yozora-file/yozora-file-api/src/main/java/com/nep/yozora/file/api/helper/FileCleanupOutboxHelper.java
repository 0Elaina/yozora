package com.nep.yozora.file.api.helper;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.outbox.service.OutboxPublisher;
import com.nep.yozora.file.api.constants.FileEventConstants;
import com.nep.yozora.file.api.model.event.MediaCleanupRequestedEvent;

import lombok.extern.slf4j.Slf4j;

/**
 * 废弃媒体与文件资产清理 Outbox 公共发布助手
 * 统一供上游业务服务在当前业务事务内写入清理事件，或在事务外认领失败后于独立短事务静默补偿回收
 */
@Slf4j
public class FileCleanupOutboxHelper {

    private final OutboxPublisher outboxPublisher;
    private final TransactionTemplate requiresNewTransactionTemplate;

    public FileCleanupOutboxHelper(
            OutboxPublisher outboxPublisher,
            PlatformTransactionManager transactionManager) {
        this.outboxPublisher = outboxPublisher;
        this.requiresNewTransactionTemplate = new TransactionTemplate(transactionManager);
        this.requiresNewTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 在当前事务内写入废弃文件与公开桶 HLS 目录清理事件
     *
     * @param fileIds        待逻辑删除的文件资产 ID 集合
     * @param publicPrefixes 待物理清理的公开桶 HLS 目录前缀集合
     */
    public void publishInTransaction(Collection<Long> fileIds, Collection<String> publicPrefixes) {
        List<Long> validFileIds = normalizeFileIds(fileIds);
        List<String> validPrefixes = normalizePrefixes(publicPrefixes);
        if (validFileIds.isEmpty() && validPrefixes.isEmpty()) {
            return;
        }
        outboxPublisher.publish(
                FileEventConstants.WORK_EXCHANGE,
                FileEventConstants.ROUTING_KEY_MEDIA_CLEANUP_REQUEST,
                FileEventConstants.EVENT_TYPE_MEDIA_CLEANUP_REQUESTED,
                new MediaCleanupRequestedEvent(validFileIds, validPrefixes));
    }

    /**
     * 在当前事务内写入单个文件资产清理事件
     *
     * @param fileId 待逻辑删除的文件资产 ID
     */
    public void publishFileIdInTransaction(Long fileId) {
        if (fileId != null && fileId > 0) {
            publishInTransaction(List.of(fileId), List.of());
        }
    }

    /**
     * 在当前事务内写入多个文件资产清理事件
     *
     * @param fileIds 待逻辑删除的文件资产 ID 集合
     */
    public void publishFileIdsInTransaction(Collection<Long> fileIds) {
        publishInTransaction(fileIds, List.of());
    }

    /**
     * 在给定业务事务内执行落库，并严格依据事务完成状态决定是否补偿清理已认领文件
     * 仅在事务未开启即失败或明确回滚时补偿；若提交结果未知则保留文件并输出告警，避免误删已生效资产
     *
     * @param transactionTemplate 业务事务模板
     * @param claimedFileIds      本次事务前已独占认领的文件资产 ID 集合
     * @param contextLabel        业务上下文标识（用于未知提交结果告警排查）
     * @param action              事务内业务逻辑
     * @param <T>                 返回值类型
     * @return 事务执行结果
     */
    public <T> T executeWithRollbackCompensation(
            TransactionTemplate transactionTemplate,
            Collection<Long> claimedFileIds,
            String contextLabel,
            Supplier<T> action) {
        List<Long> validFileIds = normalizeFileIds(claimedFileIds);
        if (validFileIds.isEmpty()) {
            return transactionTemplate.execute(status -> action.get());
        }
        boolean[] synchronizationRegistered = {false};
        try {
            return transactionTemplate.execute(status -> {
                if (TransactionSynchronizationManager.isSynchronizationActive()) {
                    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                        @Override
                        public void afterCompletion(int completionStatus) {
                            if (completionStatus == STATUS_ROLLED_BACK) {
                                compensateFilesQuietly(validFileIds);
                            } else if (completionStatus == STATUS_UNKNOWN) {
                                log.warn("业务事务提交结果未知，保留已认领文件待核对避免误删: context={}, fileIds={}",
                                        contextLabel, validFileIds);
                            }
                        }
                    });
                    synchronizationRegistered[0] = true;
                }
                return action.get();
            });
        } catch (RuntimeException ex) {
            if (!synchronizationRegistered[0]) {
                compensateFilesQuietly(validFileIds);
            }
            throw ex;
        }
    }

    /**
     * 无返回值的事务执行与回滚补偿重载
     *
     * @param transactionTemplate 业务事务模板
     * @param claimedFileIds      本次事务前已独占认领的文件资产 ID 集合
     * @param contextLabel        业务上下文标识（用于未知提交结果告警排查）
     * @param action              事务内业务逻辑
     */
    public void executeWithoutResultWithRollbackCompensation(
            TransactionTemplate transactionTemplate,
            Collection<Long> claimedFileIds,
            String contextLabel,
            Runnable action) {
        executeWithRollbackCompensation(transactionTemplate, claimedFileIds, contextLabel, () -> {
            action.run();
            return null;
        });
    }

    /**
     * 在独立新事务内静默写入单个已认领文件的补偿清理事件（吞掉次生异常，避免掩盖主异常）
     *
     * @param fileId 已认领但业务未落库或未采纳的文件资产 ID
     */
    public void compensateFileQuietly(Long fileId) {
        if (fileId != null && fileId > 0) {
            compensateFilesQuietly(List.of(fileId));
        }
    }

    /**
     * 在独立新事务内静默写入多个已认领文件的补偿清理事件（吞掉次生异常，避免掩盖主异常）
     *
     * @param fileIds 已认领但业务未落库或未采纳的文件资产 ID 集合
     */
    public void compensateFilesQuietly(Collection<Long> fileIds) {
        List<Long> validFileIds = normalizeFileIds(fileIds);
        if (validFileIds.isEmpty()) {
            return;
        }
        try {
            requiresNewTransactionTemplate.executeWithoutResult(status -> outboxPublisher.publish(
                    FileEventConstants.WORK_EXCHANGE,
                    FileEventConstants.ROUTING_KEY_MEDIA_CLEANUP_REQUEST,
                    FileEventConstants.EVENT_TYPE_MEDIA_CLEANUP_REQUESTED,
                    new MediaCleanupRequestedEvent(validFileIds, List.of())));
        } catch (RuntimeException ex) {
            log.warn("写入文件资产补偿清理 Outbox 失败: fileIds={}", validFileIds, ex);
        }
    }

    private List<Long> normalizeFileIds(Collection<Long> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            return List.of();
        }
        return fileIds.stream()
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .distinct()
                .toList();
    }

    private List<String> normalizePrefixes(Collection<String> publicPrefixes) {
        if (publicPrefixes == null || publicPrefixes.isEmpty()) {
            return List.of();
        }
        return publicPrefixes.stream()
                .filter(StringUtils::hasText)
                .map(String::strip)
                .distinct()
                .toList();
    }
}
