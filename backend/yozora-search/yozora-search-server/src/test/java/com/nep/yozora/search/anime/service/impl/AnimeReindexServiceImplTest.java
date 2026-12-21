package com.nep.yozora.search.anime.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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

    private AnimeReindexServiceImpl reindexService;

    @BeforeEach
    void setUp() {
        SearchIndexProperties indexProps = new SearchIndexProperties(
                "yozora_animes", 10, Duration.ofMinutes(30), Duration.ofDays(7), Duration.ofHours(1));
        Executor directExecutor = Runnable::run;
        reindexService = new AnimeReindexServiceImpl(
                animeInternalClient,
                animeIndexSyncService,
                animeIndexManager,
                reindexWindowBuffer,
                redisHelper,
                indexProps,
                directExecutor);
    }

    @Test
    void triggerReindexRejectsConcurrentExecutionWhenLockHeld() {
        when(redisHelper.setIfAbsent(eq(SearchRedisConstants.ANIME_REINDEX_LOCK_KEY), any(), any()))
                .thenReturn(false);

        assertThatThrownBy(() -> reindexService.triggerReindex())
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(SearchApiCode.SEARCH_REINDEX_IN_PROGRESS);
    }

    @Test
    void triggerReindexSwitchesAliasReplaysWindowAndReleasesLock() {
        when(redisHelper.setIfAbsent(eq(SearchRedisConstants.ANIME_REINDEX_LOCK_KEY), any(), any()))
                .thenReturn(true);
        when(animeIndexManager.createPhysicalIndex()).thenReturn("yozora_animes_20261221");
        AnimeIndexDocumentDTO doc = AnimeIndexDocumentDTO.builder().id(101L).title("测试番剧").build();
        when(animeInternalClient.scanPublishedSearchDocuments(new AnimeIndexScanRequest(null, 10)))
                .thenReturn(ApiResponse.success(List.of(doc)));
        when(animeIndexSyncService.bulkIndexBatch("yozora_animes_20261221", List.of(doc))).thenReturn(1);
        when(reindexWindowBuffer.drain()).thenReturn(Set.of(202L));
        when(animeIndexSyncService.replayWindowAnimes(Set.of(202L)))
                .thenReturn(new ManualSyncResultVO(1, 1, 0));

        ReindexTriggerVO triggerVO = reindexService.triggerReindex();

        assertThat(triggerVO.status()).isEqualTo(ReindexTaskStatus.RUNNING);
        verify(animeIndexManager).refreshIndex("yozora_animes_20261221");
        verify(animeIndexManager).switchAliasAndCleanup("yozora_animes_20261221");
        verify(animeIndexSyncService).replayWindowAnimes(Set.of(202L));
        verify(animeIndexManager).refreshIndex("yozora_animes");
        verify(redisHelper).deleteIfEquals(SearchRedisConstants.ANIME_REINDEX_LOCK_KEY, triggerVO.taskId());

        ArgumentCaptor<Object> stateCaptor = ArgumentCaptor.forClass(Object.class);
        verify(redisHelper, org.mockito.Mockito.atLeastOnce())
                .setJson(eq(SearchRedisConstants.ANIME_REINDEX_STATUS_KEY), stateCaptor.capture(), any());
        ReindexTaskState finalState = (ReindexTaskState) stateCaptor.getValue();
        assertThat(finalState.status()).isEqualTo(ReindexTaskStatus.SUCCEEDED);
        assertThat(finalState.indexedCount()).isEqualTo(1L);
        assertThat(finalState.windowReplayedCount()).isEqualTo(1L);
    }

    @Test
    void triggerReindexCleansUpNewIndexAndReleasesLockOnFailure() {
        when(redisHelper.setIfAbsent(eq(SearchRedisConstants.ANIME_REINDEX_LOCK_KEY), any(), any()))
                .thenReturn(true);
        when(animeIndexManager.createPhysicalIndex()).thenReturn("yozora_animes_failed");
        when(animeInternalClient.scanPublishedSearchDocuments(any()))
                .thenThrow(new RuntimeException("上游不可用"));

        ReindexTriggerVO triggerVO = reindexService.triggerReindex();

        verify(animeIndexManager).deletePhysicalIndexQuietly("yozora_animes_failed");
        verify(animeIndexManager, never()).switchAliasAndCleanup(any());
        verify(redisHelper).deleteIfEquals(SearchRedisConstants.ANIME_REINDEX_LOCK_KEY, triggerVO.taskId());
    }
}
