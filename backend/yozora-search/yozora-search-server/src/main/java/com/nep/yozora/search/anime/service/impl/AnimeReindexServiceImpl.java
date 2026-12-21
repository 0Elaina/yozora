package com.nep.yozora.search.anime.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;

import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.anime.api.model.dto.AnimeIndexScanRequest;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.context.TraceHeaders;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.ResponseUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.search.anime.model.dto.ReindexTaskState;
import com.nep.yozora.search.anime.model.enums.ReindexTaskStatus;
import com.nep.yozora.search.anime.model.vo.ReindexTriggerVO;
import com.nep.yozora.search.anime.model.vo.SearchIndexStatusVO;
import com.nep.yozora.search.anime.service.AnimeIndexSyncService;
import com.nep.yozora.search.anime.service.AnimeReindexService;
import com.nep.yozora.search.anime.support.AnimeIndexManager;
import com.nep.yozora.search.anime.support.AnimeIndexSnapshot;
import com.nep.yozora.search.anime.support.ReindexWindowBuffer;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.common.constants.SearchRedisConstants;
import com.nep.yozora.search.config.SearchAsyncConfig;
import com.nep.yozora.search.config.properties.SearchIndexProperties;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class AnimeReindexServiceImpl implements AnimeReindexService {

    private static final int ERROR_MESSAGE_MAX_LENGTH = 500;

    private final AnimeInternalClient animeInternalClient;
    private final AnimeIndexSyncService animeIndexSyncService;
    private final AnimeIndexManager animeIndexManager;
    private final ReindexWindowBuffer reindexWindowBuffer;
    private final RedisHelper redisHelper;
    private final SearchIndexProperties indexProperties;
    private final Executor reindexExecutor;

    public AnimeReindexServiceImpl(
            AnimeInternalClient animeInternalClient,
            AnimeIndexSyncService animeIndexSyncService,
            AnimeIndexManager animeIndexManager,
            ReindexWindowBuffer reindexWindowBuffer,
            RedisHelper redisHelper,
            SearchIndexProperties indexProperties,
            @Qualifier(SearchAsyncConfig.REINDEX_EXECUTOR) Executor reindexExecutor) {
        this.animeInternalClient = animeInternalClient;
        this.animeIndexSyncService = animeIndexSyncService;
        this.animeIndexManager = animeIndexManager;
        this.reindexWindowBuffer = reindexWindowBuffer;
        this.redisHelper = redisHelper;
        this.indexProperties = indexProperties;
        this.reindexExecutor = reindexExecutor;
    }

    @Override
    public ReindexTriggerVO triggerReindex() {
        String taskId = UUID.randomUUID().toString().replace("-", "");
        boolean acquired = redisHelper.setIfAbsent(
                SearchRedisConstants.ANIME_REINDEX_LOCK_KEY,
                taskId,
                indexProperties.reindexLockTtl());
        if (!acquired) {
            throw new BusinessException(SearchApiCode.SEARCH_REINDEX_IN_PROGRESS);
        }

        OffsetDateTime startedAt = TimeUtils.utcNow();
        String requestId = MDC.get(TraceHeaders.MDC_KEY);
        try {
            reindexWindowBuffer.clear();
            saveTaskState(ReindexTaskState.builder()
                    .taskId(taskId)
                    .status(ReindexTaskStatus.RUNNING)
                    .indexedCount(0L)
                    .windowReplayedCount(0L)
                    .startedAt(startedAt)
                    .build());
            reindexExecutor.execute(() -> runReindexTask(taskId, startedAt, requestId));
            log.info("管理端已触发番剧 ES 异步全量重建: operatorId={}, taskId={}",
                    AuthContext.currentAccountId(), taskId);
            return new ReindexTriggerVO(taskId, ReindexTaskStatus.RUNNING, startedAt);
        } catch (RuntimeException ex) {
            redisHelper.deleteIfEquals(SearchRedisConstants.ANIME_REINDEX_LOCK_KEY, taskId);
            saveTaskState(ReindexTaskState.builder()
                    .taskId(taskId)
                    .status(ReindexTaskStatus.FAILED)
                    .indexedCount(0L)
                    .windowReplayedCount(0L)
                    .startedAt(startedAt)
                    .finishedAt(TimeUtils.utcNow())
                    .errorMessage(truncateError(ex.getMessage()))
                    .build());
            throw ex;
        }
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

    void runReindexTask(String taskId, OffsetDateTime startedAt, String requestId) {
        String previousRequestId = MDC.get(TraceHeaders.MDC_KEY);
        if (requestId != null) {
            MDC.put(TraceHeaders.MDC_KEY, requestId);
        }

        String newIndex = null;
        long indexedCount = 0L;
        long replayedCount = 0L;
        boolean aliasSwitched = false;
        try {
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

            animeIndexManager.refreshIndex(newIndex);
            animeIndexManager.switchAliasAndCleanup(newIndex);
            aliasSwitched = true;

            // 切别名后原子提取并补刷窗口期内抵达的并发变更，避免切换瞬间丢更新
            Set<Long> windowIds = reindexWindowBuffer.drain();
            if (!windowIds.isEmpty()) {
                animeIndexSyncService.replayWindowAnimes(windowIds);
                animeIndexManager.refreshIndex(indexProperties.animeAlias());
                replayedCount = windowIds.size();
            }

            saveTaskState(ReindexTaskState.builder()
                    .taskId(taskId)
                    .status(ReindexTaskStatus.SUCCEEDED)
                    .targetIndex(newIndex)
                    .indexedCount(indexedCount)
                    .windowReplayedCount(replayedCount)
                    .startedAt(startedAt)
                    .finishedAt(TimeUtils.utcNow())
                    .build());
            log.info("番剧 ES 零停机全量重建完成: taskId={}, targetIndex={}, indexedCount={}, windowReplayed={}",
                    taskId, newIndex, indexedCount, replayedCount);
        } catch (RuntimeException ex) {
            log.error("番剧 ES 零停机全量重建失败: taskId={}, targetIndex={}", taskId, newIndex, ex);
            if (newIndex != null && !aliasSwitched) {
                animeIndexManager.deletePhysicalIndexQuietly(newIndex);
            }
            saveTaskState(ReindexTaskState.builder()
                    .taskId(taskId)
                    .status(ReindexTaskStatus.FAILED)
                    .targetIndex(newIndex)
                    .indexedCount(indexedCount)
                    .windowReplayedCount(replayedCount)
                    .startedAt(startedAt)
                    .finishedAt(TimeUtils.utcNow())
                    .errorMessage(truncateError(ex.getMessage()))
                    .build());
        } finally {
            redisHelper.deleteIfEquals(SearchRedisConstants.ANIME_REINDEX_LOCK_KEY, taskId);
            if (previousRequestId != null) {
                MDC.put(TraceHeaders.MDC_KEY, previousRequestId);
            } else {
                MDC.remove(TraceHeaders.MDC_KEY);
            }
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
