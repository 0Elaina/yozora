package com.nep.yozora.search.anime.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.ApplicationEventPublisher;

import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.anime.api.model.dto.AnimeIndexScanRequest;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.search.anime.model.dto.ReindexTaskState;
import com.nep.yozora.search.anime.model.enums.ReindexTaskStatus;
import com.nep.yozora.search.anime.model.vo.ManualSyncResultVO;
import com.nep.yozora.search.anime.model.vo.ReindexTriggerVO;
import com.nep.yozora.search.anime.service.AnimeIndexSyncService;
import com.nep.yozora.search.anime.support.AnimeIndexManager;
import com.nep.yozora.search.anime.support.AnimeIndexWriteCoordinator;
import com.nep.yozora.search.anime.support.ReindexWindowBuffer;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.common.constants.SearchRedisConstants;
import com.nep.yozora.search.config.properties.SearchIndexProperties;

@ExtendWith(MockitoExtension.class)
class AnimeReindexServiceImplTest {

    @Mock
    private AnimeInternalClient animeInternalClient;

    @Mock
    private AnimeIndexSyncService animeIndexSyncService;

    @Mock
    private AnimeIndexManager animeIndexManager;

    @Mock
    private ReindexWindowBuffer reindexWindowBuffer;

    @Mock
    private RedisHelper redisHelper;

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RLock reindexLock;

    @Mock
    private RLock writeFairLock;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private AnimeReindexServiceImpl reindexService;

    @BeforeEach
    void setUp() throws Exception {
        SearchIndexProperties indexProps = new SearchIndexProperties(
                "yozora_animes", 10, Duration.ofSeconds(30), Duration.ofDays(7), Duration.ofHours(1));
        Executor directExecutor = Runnable::run;
        lenient().when(redissonClient.getLock(SearchRedisConstants.ANIME_REINDEX_LOCK_KEY)).thenReturn(reindexLock);
        lenient().when(redissonClient.getFairLock(SearchRedisConstants.ANIME_INDEX_WRITE_LOCK_KEY))
                .thenReturn(writeFairLock);
        lenient().when(writeFairLock.tryLock(anyLong(), eq(TimeUnit.MILLISECONDS))).thenReturn(true);
        reindexService = new AnimeReindexServiceImpl(
                animeInternalClient,
                animeIndexSyncService,
                animeIndexManager,
                reindexWindowBuffer,
                new AnimeIndexWriteCoordinator(redissonClient, indexProps),
                redisHelper,
                redissonClient,
                indexProps,
                eventPublisher,
                directExecutor);
    }

    @Test
    void triggerReindexRejectsConcurrentExecutionWhenLockHeld() throws Exception {
        when(reindexLock.tryLock(0, TimeUnit.SECONDS)).thenReturn(false);

        assertThatThrownBy(() -> reindexService.triggerReindex())
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(SearchApiCode.SEARCH_REINDEX_IN_PROGRESS);
    }

    @Test
    void triggerReindexReplaysWindowToNewIndexBeforeSwitchingAliasAndCleaningOldIndices() throws Exception {
        when(reindexLock.tryLock(0, TimeUnit.SECONDS)).thenReturn(true);
        when(animeIndexManager.createPhysicalIndex()).thenReturn("yozora_animes_new");
        AnimeIndexDocumentDTO doc = AnimeIndexDocumentDTO.builder().id(101L).title("测试番剧").build();
        when(animeInternalClient.scanPublishedSearchDocuments(new AnimeIndexScanRequest(null, 10)))
                .thenReturn(ApiResponse.success(List.of(doc)));
        when(animeIndexSyncService.bulkIndexBatch("yozora_animes_new", List.of(doc))).thenReturn(1);
        when(reindexWindowBuffer.drain()).thenReturn(Set.of(202L), Set.of(303L));
        when(animeIndexSyncService.syncAnimesToIndex("yozora_animes_new", Set.of(202L)))
                .thenReturn(new ManualSyncResultVO(1, 1, 0));
        when(animeIndexSyncService.syncAnimesToIndex("yozora_animes_new", Set.of(303L)))
                .thenReturn(new ManualSyncResultVO(1, 0, 1));
        when(animeIndexManager.switchAlias("yozora_animes_new")).thenReturn(List.of("yozora_animes_old"));

        ReindexTriggerVO triggerVO = reindexService.triggerReindex();

        assertThat(triggerVO.status()).isEqualTo(ReindexTaskStatus.RUNNING);
        InOrder order = inOrder(animeIndexSyncService, animeIndexManager);
        order.verify(animeIndexSyncService).syncAnimesToIndex("yozora_animes_new", Set.of(202L));
        order.verify(animeIndexSyncService).syncAnimesToIndex("yozora_animes_new", Set.of(303L));
        order.verify(animeIndexManager).refreshIndex("yozora_animes_new");
        order.verify(animeIndexManager).switchAlias("yozora_animes_new");
        order.verify(animeIndexManager).cleanupOldIndices(List.of("yozora_animes_old"));

        verify(eventPublisher).publishEvent(any(com.nep.yozora.search.common.event.AnimeIndexRebuiltEvent.class));
        verify(reindexLock).unlock();

        ArgumentCaptor<Object> stateCaptor = ArgumentCaptor.forClass(Object.class);
        verify(redisHelper, org.mockito.Mockito.atLeastOnce())
                .setJson(eq(SearchRedisConstants.ANIME_REINDEX_STATUS_KEY), stateCaptor.capture(), any());
        ReindexTaskState finalState = (ReindexTaskState) stateCaptor.getValue();
        assertThat(finalState.status()).isEqualTo(ReindexTaskStatus.SUCCEEDED);
        assertThat(finalState.indexedCount()).isEqualTo(1L);
        assertThat(finalState.windowReplayedCount()).isEqualTo(2L);
    }

    @Test
    void triggerReindexPreservesOldIndexAndDeletesNewIndexWhenWindowReplayFails() throws Exception {
        when(reindexLock.tryLock(0, TimeUnit.SECONDS)).thenReturn(true);
        when(animeIndexManager.createPhysicalIndex()).thenReturn("yozora_animes_failed");
        when(animeInternalClient.scanPublishedSearchDocuments(any())).thenReturn(ApiResponse.success(List.of()));
        when(reindexWindowBuffer.drain()).thenReturn(Set.of(202L));
        when(animeIndexSyncService.syncAnimesToIndex("yozora_animes_failed", Set.of(202L)))
                .thenThrow(new RuntimeException("补刷下游超时"));

        reindexService.triggerReindex();

        verify(animeIndexManager).deleteUnaliasedIndexQuietly("yozora_animes_failed");
        verify(animeIndexManager, never()).switchAlias(any());
        verify(animeIndexManager, never()).cleanupOldIndices(any());
        verify(reindexLock).unlock();
    }

    @Test
    void runReindexTaskSkipsStateWriteAndRebuildWhenAcceptanceAlreadyCancelled() throws Exception {
        CompletableFuture<Boolean> acceptanceFuture = CompletableFuture.completedFuture(false);

        reindexService.runReindexTask("task-cancelled", OffsetDateTime.now(), null, acceptanceFuture);

        verify(reindexLock, never()).tryLock(0, TimeUnit.SECONDS);
        verify(reindexWindowBuffer, never()).clear();
        verify(redisHelper, never()).setJson(eq(SearchRedisConstants.ANIME_REINDEX_STATUS_KEY), any(), any());
        verify(animeIndexManager, never()).createPhysicalIndex();
    }

    @Test
    void runReindexTaskUnlocksWithoutWritingStateWhenCancelledDuringTryLock() throws Exception {
        CompletableFuture<Boolean> acceptanceFuture = new CompletableFuture<>();
        when(reindexLock.tryLock(0, TimeUnit.SECONDS)).thenAnswer(invocation -> {
            // 模拟工作线程抢锁返回前，调用方已因超时将 acceptanceFuture 原子置为 false
            acceptanceFuture.complete(false);
            return true;
        });

        reindexService.runReindexTask("task-raced", OffsetDateTime.now(), null, acceptanceFuture);

        verify(reindexLock).unlock();
        verify(reindexWindowBuffer, never()).clear();
        verify(redisHelper, never()).setJson(eq(SearchRedisConstants.ANIME_REINDEX_STATUS_KEY), any(), any());
        verify(animeIndexManager, never()).createPhysicalIndex();
    }

    @Test
    void runReindexTaskCleansUpTempIndexAndMarksFailedWhenInterruptedDuringShutdown() throws Exception {
        CompletableFuture<Boolean> acceptanceFuture = new CompletableFuture<>();
        when(reindexLock.tryLock(0, TimeUnit.SECONDS)).thenReturn(true);
        when(animeIndexManager.createPhysicalIndex()).thenAnswer(invocation -> {
            // 模拟建完临时索引后容器停机向工作线程发送中断信号
            Thread.currentThread().interrupt();
            return "yozora_animes_temp_interrupted";
        });

        try {
            reindexService.runReindexTask("task-interrupted", OffsetDateTime.now(), null, acceptanceFuture);

            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            verify(animeIndexManager).deleteUnaliasedIndexQuietly("yozora_animes_temp_interrupted");
            verify(animeInternalClient, never()).scanPublishedSearchDocuments(any());
            verify(reindexLock).unlock();
        } finally {
            Thread.interrupted();
        }
    }
}
