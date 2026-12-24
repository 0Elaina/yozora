package com.nep.yozora.file.api.helper;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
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
