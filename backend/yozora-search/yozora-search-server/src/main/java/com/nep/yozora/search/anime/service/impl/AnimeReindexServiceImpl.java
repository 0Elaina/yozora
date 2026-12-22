package com.nep.yozora.search.anime.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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
        CompletableFuture<Boolean> acceptanceFuture = new CompletableFuture<>();
        try {
            // 由异步工作线程持有 Redisson RLock 并启用看门狗续期，acceptanceFuture 作为唯一原子受理裁决点
            reindexExecutor.execute(() -> runReindexTask(taskId, startedAt, requestId, acceptanceFuture));
        } catch (RejectedExecutionException ex) {
            throw new BusinessException(SearchApiCode.SEARCH_REINDEX_IN_PROGRESS);
        }

        boolean accepted;
        try {
            accepted = acceptanceFuture.get(LOCK_ACK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException ex) {
            // 与工作线程原子竞争裁决：若成功置为 false，说明任务已取消不会执行；否则工作线程已先行确认受理
            if (acceptanceFuture.complete(false)) {
                throw new BusinessException(SearchApiCode.SEARCH_REINDEX_IN_PROGRESS);
            }
            accepted = resolveCompletedAcceptance(acceptanceFuture);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            if (acceptanceFuture.complete(false)) {
                throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "等待全量重建锁结果被中断，请稍后重试", ex);
            }
            accepted = resolveCompletedAcceptance(acceptanceFuture);
        } catch (ExecutionException ex) {
            throw mapTriggerExecutionException(ex.getCause());
        }
        if (!accepted) {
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
            CompletableFuture<Boolean> acceptanceFuture) {
        if (acceptanceFuture.isDone()) {
            return;
        }
        RLock reindexLock = redissonClient.getLock(SearchRedisConstants.ANIME_REINDEX_LOCK_KEY);
        boolean locked;
        try {
            locked = reindexLock.tryLock(0, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            acceptanceFuture.completeExceptionally(ex);
            return;
        } catch (RuntimeException ex) {
            acceptanceFuture.completeExceptionally(ex);
            return;
        }
        if (!locked) {
            acceptanceFuture.complete(false);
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
        boolean interruptedDuringRun = false;
        try {
            // 先完成唯一原子受理裁决再写入任何任务状态或清空缓冲，杜绝已超时取消的请求污染 RUNNING 状态
            if (!acceptanceFuture.complete(true)) {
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
                checkReindexInterrupted();
                List<AnimeIndexDocumentDTO> batch = ResponseUtils.getListData(
                        animeInternalClient.scanPublishedSearchDocuments(new AnimeIndexScanRequest(afterId, batchSize)));
                if (batch.isEmpty()) {
                    break;
                }
                checkReindexInterrupted();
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
            checkReindexInterrupted();
            Set<Long> preSwitchIds = reindexWindowBuffer.drain();
            if (!preSwitchIds.isEmpty()) {
                animeIndexSyncService.syncAnimesToIndex(newIndex, preSwitchIds);
                replayedCount.addAndGet(preSwitchIds.size());
            }

            // 在统一写入协调锁内完成最终一次窗口期补刷、刷新与原子切别名，确保新索引 100% 最新后再对外暴露
            checkReindexInterrupted();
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
            if (Thread.interrupted()) {
                interruptedDuringRun = true;
            }
            if (ex instanceof CancellationException) {
                interruptedDuringRun = true;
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
            DistributedLockHelper.unlockQuietly(reindexLock, SearchRedisConstants.ANIME_REINDEX_LOCK_KEY);
            if (previousRequestId != null) {
                MDC.put(TraceHeaders.MDC_KEY, previousRequestId);
            } else {
                MDC.remove(TraceHeaders.MDC_KEY);
            }
            if (interruptedDuringRun) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private boolean resolveCompletedAcceptance(CompletableFuture<Boolean> acceptanceFuture) {
        try {
            return Boolean.TRUE.equals(acceptanceFuture.get());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "等待全量重建锁结果被中断，请稍后重试", ex);
        } catch (ExecutionException ex) {
            throw mapTriggerExecutionException(ex.getCause());
        }
    }

    private BusinessException mapTriggerExecutionException(Throwable cause) {
        if (cause instanceof BusinessException businessException) {
            return businessException;
        }
        return new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "触发全量重建失败，请稍后重试", cause);
    }

    private void publishRebuiltEventQuietly(
            String taskId, String targetIndex, long indexedCount, OffsetDateTime occurredAt) {
        try {
            eventPublisher.publishEvent(new AnimeIndexRebuiltEvent(taskId, targetIndex, indexedCount, occurredAt));
        } catch (RuntimeException ex) {
            log.warn("发布番剧索引重建完成服务内事件失败: taskId={}, targetIndex={}", taskId, targetIndex, ex);
        }
    }

    private void checkReindexInterrupted() {
        if (Thread.interrupted()) {
            throw new CancellationException("全量重建任务因服务停机被中断");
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
