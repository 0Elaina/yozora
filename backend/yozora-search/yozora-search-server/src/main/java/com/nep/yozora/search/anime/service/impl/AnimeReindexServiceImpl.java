package com.nep.yozora.search.anime.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.anime.api.model.dto.AnimeIndexScanRequest;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.context.TraceHeaders;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.ResponseUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.redis.helper.DistributedLockHelper;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.search.anime.model.dto.ReindexTaskState;
import com.nep.yozora.search.anime.model.enums.ReindexTaskStatus;
import com.nep.yozora.search.anime.model.vo.ReindexTriggerVO;
import com.nep.yozora.search.anime.model.vo.SearchIndexStatusVO;
import com.nep.yozora.search.anime.service.AnimeIndexSyncService;
import com.nep.yozora.search.anime.service.AnimeReindexService;
import com.nep.yozora.search.anime.support.AnimeIndexManager;
import com.nep.yozora.search.anime.support.AnimeIndexSnapshot;
import com.nep.yozora.search.anime.support.AnimeIndexWriteCoordinator;
import com.nep.yozora.search.anime.support.ReindexWindowBuffer;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.common.constants.SearchRedisConstants;
import com.nep.yozora.search.common.event.AnimeIndexRebuiltEvent;
import com.nep.yozora.search.config.SearchAsyncConfig;
import com.nep.yozora.search.config.properties.SearchIndexProperties;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class AnimeReindexServiceImpl implements AnimeReindexService {

    private static final int ERROR_MESSAGE_MAX_LENGTH = 500;
    private static final long LOCK_ACK_TIMEOUT_SECONDS = 5L;

    private final AnimeInternalClient animeInternalClient;
    private final AnimeIndexSyncService animeIndexSyncService;
    private final AnimeIndexManager animeIndexManager;
    private final ReindexWindowBuffer reindexWindowBuffer;
    private final AnimeIndexWriteCoordinator writeCoordinator;
    private final RedisHelper redisHelper;
    private final RedissonClient redissonClient;
    private final SearchIndexProperties indexProperties;
    private final ApplicationEventPublisher eventPublisher;
    private final Executor reindexExecutor;

    public AnimeReindexServiceImpl(
            AnimeInternalClient animeInternalClient,
            AnimeIndexSyncService animeIndexSyncService,
            AnimeIndexManager animeIndexManager,
            ReindexWindowBuffer reindexWindowBuffer,
            AnimeIndexWriteCoordinator writeCoordinator,
            RedisHelper redisHelper,
            RedissonClient redissonClient,
            SearchIndexProperties indexProperties,
            ApplicationEventPublisher eventPublisher,
            @Qualifier(SearchAsyncConfig.REINDEX_EXECUTOR) Executor reindexExecutor) {
        this.animeInternalClient = animeInternalClient;
        this.animeIndexSyncService = animeIndexSyncService;
        this.animeIndexManager = animeIndexManager;
        this.reindexWindowBuffer = reindexWindowBuffer;
        this.writeCoordinator = writeCoordinator;
        this.redisHelper = redisHelper;
        this.redissonClient = redissonClient;
        this.indexProperties = indexProperties;
        this.eventPublisher = eventPublisher;
        this.reindexExecutor = reindexExecutor;
    }

    @Override
    public ReindexTriggerVO triggerReindex() {
        String taskId = UUID.randomUUID().toString().replace("-", "");
        OffsetDateTime startedAt = TimeUtils.utcNow();
        String requestId = MDC.get(TraceHeaders.MDC_KEY);
        CompletableFuture<Boolean> lockFuture = new CompletableFuture<>();
        AtomicBoolean cancelled = new AtomicBoolean(false);
        try {
            // 由异步工作线程持有 Redisson RLock 并启用看门狗续期，通过 Future 向调用方同步反馈抢锁结果
            reindexExecutor.execute(() -> runReindexTask(taskId, startedAt, requestId, lockFuture, cancelled));
        } catch (RejectedExecutionException ex) {
            throw new BusinessException(SearchApiCode.SEARCH_REINDEX_IN_PROGRESS);
        }

        boolean acquired;
        try {
            acquired = lockFuture.get(LOCK_ACK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            cancelled.set(true);
            lockFuture.cancel(false);
            Thread.currentThread().interrupt();
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "等待全量重建锁结果被中断，请稍后重试", ex);
        } catch (TimeoutException ex) {
            cancelled.set(true);
            lockFuture.cancel(false);
            throw new BusinessException(SearchApiCode.SEARCH_REINDEX_IN_PROGRESS);
        } catch (ExecutionException ex) {
            cancelled.set(true);
            if (ex.getCause() instanceof BusinessException businessException) {
                throw businessException;
            }
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "触发全量重建失败，请稍后重试", ex.getCause());
        }
        if (!acquired) {
            throw new BusinessException(SearchApiCode.SEARCH_REINDEX_IN_PROGRESS);
        }

        log.info("管理端已触发番剧 ES 异步全量重建: operatorId={}, taskId={}",
                AuthContext.currentAccountId(), taskId);
        return new ReindexTriggerVO(taskId, ReindexTaskStatus.RUNNING, startedAt);
    }

    @Override
    public SearchIndexStatusVO getIndexStatus() {
        AnimeIndexSnapshot snapshot = animeIndexManager.getIndexSnapshot();
        ReindexTaskState taskState = redisHelper.getJson(
                SearchRedisConstants.ANIME_REINDEX_STATUS_KEY, ReindexTaskState.class)
                .orElseGet(ReindexTaskState::idle);
        return new SearchIndexStatusVO(
                snapshot.alias(),
                snapshot.activeIndices(),
                snapshot.documentCount(),
                taskState);
    }

    void runReindexTask(
            String taskId,
            OffsetDateTime startedAt,
            String requestId,
            CompletableFuture<Boolean> lockFuture,
            AtomicBoolean cancelled) {
        if (cancelled.get()) {
            lockFuture.complete(false);
            return;
        }
        RLock reindexLock = redissonClient.getLock(SearchRedisConstants.ANIME_REINDEX_LOCK_KEY);
        boolean locked;
        try {
            locked = reindexLock.tryLock(0, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            lockFuture.completeExceptionally(ex);
            return;
        } catch (RuntimeException ex) {
            lockFuture.completeExceptionally(ex);
            return;
        }
        if (!locked) {
            lockFuture.complete(false);
            return;
        }

        String previousRequestId = MDC.get(TraceHeaders.MDC_KEY);
        if (requestId != null) {
            MDC.put(TraceHeaders.MDC_KEY, requestId);
        }

        String newIndex = null;
        long indexedCount = 0L;
        AtomicLong replayedCount = new AtomicLong(0L);
        boolean aliasSwitched = false;
        try {
            // 若调用方已因等待超时取消，直接放弃重建并在 finally 释放锁
            if (cancelled.get()) {
                lockFuture.complete(false);
                return;
            }
            reindexWindowBuffer.clear();
            saveTaskState(ReindexTaskState.builder()
                    .taskId(taskId)
                    .status(ReindexTaskStatus.RUNNING)
                    .indexedCount(0L)
                    .windowReplayedCount(0L)
                    .startedAt(startedAt)
                    .build());
            if (!lockFuture.complete(true) || cancelled.get()) {
                return;
            }

            newIndex = animeIndexManager.createPhysicalIndex();
            saveTaskState(ReindexTaskState.builder()
                    .taskId(taskId)
                    .status(ReindexTaskStatus.RUNNING)
                    .targetIndex(newIndex)
                    .indexedCount(0L)
                    .windowReplayedCount(0L)
                    .startedAt(startedAt)
                    .build());

            int batchSize = indexProperties.resolvedScanBatchSize();
            Long afterId = null;
            while (true) {
                List<AnimeIndexDocumentDTO> batch = ResponseUtils.getListData(
                        animeInternalClient.scanPublishedSearchDocuments(new AnimeIndexScanRequest(afterId, batchSize)));
                if (batch.isEmpty()) {
                    break;
                }
                indexedCount += animeIndexSyncService.bulkIndexBatch(newIndex, batch);
                afterId = batch.getLast().id();

                saveTaskState(ReindexTaskState.builder()
                        .taskId(taskId)
                        .status(ReindexTaskStatus.RUNNING)
                        .targetIndex(newIndex)
                        .indexedCount(indexedCount)
                        .windowReplayedCount(0L)
                        .startedAt(startedAt)
                        .build());

                if (batch.size() < batchSize) {
                    break;
                }
            }

            // 切别名前先在锁外消化扫描窗口期内积压的变更，压缩最终切换临界区耗时
            Set<Long> preSwitchIds = reindexWindowBuffer.drain();
            if (!preSwitchIds.isEmpty()) {
                animeIndexSyncService.syncAnimesToIndex(newIndex, preSwitchIds);
                replayedCount.addAndGet(preSwitchIds.size());
            }

            // 在统一写入协调锁内完成最终一次窗口期补刷、刷新与原子切别名，确保新索引 100% 最新后再对外暴露
            final String targetIndex = newIndex;
            List<String> oldIndices = writeCoordinator.executeInterruptibly(() -> {
                Set<Long> finalWindowIds = reindexWindowBuffer.drain();
                if (!finalWindowIds.isEmpty()) {
                    animeIndexSyncService.syncAnimesToIndex(targetIndex, finalWindowIds);
                    replayedCount.addAndGet(finalWindowIds.size());
                }
                animeIndexManager.refreshIndex(targetIndex);
                return animeIndexManager.switchAlias(targetIndex);
            });
            aliasSwitched = true;

            // 确认别名已成功切换至新物理索引后，先发布内部重建完成事件通知关联缓存刷新，再回收旧物理索引
            OffsetDateTime finishedAt = TimeUtils.utcNow();
            publishRebuiltEventQuietly(taskId, newIndex, indexedCount, finishedAt);
            animeIndexManager.cleanupOldIndices(oldIndices);

            saveTaskState(ReindexTaskState.builder()
                    .taskId(taskId)
                    .status(ReindexTaskStatus.SUCCEEDED)
                    .targetIndex(newIndex)
                    .indexedCount(indexedCount)
                    .windowReplayedCount(replayedCount.get())
                    .startedAt(startedAt)
                    .finishedAt(finishedAt)
                    .build());
            log.info("番剧 ES 零停机全量重建完成: taskId={}, targetIndex={}, indexedCount={}, windowReplayed={}",
                    taskId, newIndex, indexedCount, replayedCount.get());
        } catch (RuntimeException ex) {
            if (!lockFuture.isDone()) {
                lockFuture.completeExceptionally(ex);
            }
            log.error("番剧 ES 零停机全量重建失败: taskId={}, targetIndex={}", taskId, newIndex, ex);
            if (newIndex != null && !aliasSwitched) {
                animeIndexManager.deleteUnaliasedIndexQuietly(newIndex);
            }
            saveTaskState(ReindexTaskState.builder()
                    .taskId(taskId)
                    .status(ReindexTaskStatus.FAILED)
                    .targetIndex(newIndex)
                    .indexedCount(indexedCount)
                    .windowReplayedCount(replayedCount.get())
                    .startedAt(startedAt)
                    .finishedAt(TimeUtils.utcNow())
                    .errorMessage(truncateError(ex.getMessage()))
                    .build());
        } finally {
            if (!lockFuture.isDone()) {
                lockFuture.complete(false);
            }
            DistributedLockHelper.unlockQuietly(reindexLock, SearchRedisConstants.ANIME_REINDEX_LOCK_KEY);
            if (previousRequestId != null) {
                MDC.put(TraceHeaders.MDC_KEY, previousRequestId);
            } else {
                MDC.remove(TraceHeaders.MDC_KEY);
            }
        }
    }

    private void publishRebuiltEventQuietly(
            String taskId, String targetIndex, long indexedCount, OffsetDateTime occurredAt) {
        try {
            eventPublisher.publishEvent(new AnimeIndexRebuiltEvent(taskId, targetIndex, indexedCount, occurredAt));
        } catch (RuntimeException ex) {
            log.warn("发布番剧索引重建完成服务内事件失败: taskId={}, targetIndex={}", taskId, targetIndex, ex);
        }
    }

    private void saveTaskState(ReindexTaskState state) {
        redisHelper.setJson(
                SearchRedisConstants.ANIME_REINDEX_STATUS_KEY,
                state,
                indexProperties.reindexStatusTtl());
    }

    private String truncateError(String message) {
        if (message == null || message.isBlank()) {
            return "未知异常";
        }
        return message.length() <= ERROR_MESSAGE_MAX_LENGTH
                ? message
                : message.substring(0, ERROR_MESSAGE_MAX_LENGTH);
    }
}
