package com.nep.yozora.search.anime.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.interaction.api.client.InteractionInternalClient;
import com.nep.yozora.interaction.api.model.dto.AnimeStatsInternalDTO;
import com.nep.yozora.search.anime.model.vo.ManualSyncResultVO;
import com.nep.yozora.search.anime.support.AnimeDocumentAssembler;
import com.nep.yozora.search.anime.support.AnimeIndexManager;
import com.nep.yozora.search.anime.support.AnimeIndexWriteCoordinator;
import com.nep.yozora.search.anime.support.ReindexWindowBuffer;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.config.properties.SearchIndexProperties;
import com.nep.yozora.search.config.properties.SearchScoringProperties;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ErrorCause;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.bulk.BulkResponseItem;
import co.elastic.clients.elasticsearch.core.bulk.OperationType;

@ExtendWith(MockitoExtension.class)
class AnimeIndexSyncServiceImplTest {

    @Mock
    private ElasticsearchClient elasticsearchClient;

    @Mock
    private AnimeInternalClient animeInternalClient;

    @Mock
    private InteractionInternalClient interactionInternalClient;

    @Mock
    private AnimeIndexManager indexManager;

    @Mock
    private ReindexWindowBuffer windowBuffer;

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RLock writeFairLock;

    private AnimeIndexSyncServiceImpl syncService;

    @BeforeEach
    void setUp() throws Exception {
        SearchIndexProperties indexProps = new SearchIndexProperties(
                "yozora_animes", 100, Duration.ofSeconds(30), Duration.ofDays(7), Duration.ofHours(1));
        AnimeDocumentAssembler assembler = new AnimeDocumentAssembler(
                new SearchScoringProperties(5.0, 3.0, 2.0, 0.5, 3));
        lenient().when(redissonClient.getFairLock(anyString())).thenReturn(writeFairLock);
        lenient().when(writeFairLock.tryLock(anyLong(), eq(TimeUnit.MILLISECONDS))).thenReturn(true);
        lenient().when(writeFairLock.isHeldByCurrentThread()).thenReturn(true);
        syncService = new AnimeIndexSyncServiceImpl(
                elasticsearchClient,
                animeInternalClient,
                interactionInternalClient,
                assembler,
                indexManager,
                windowBuffer,
                new AnimeIndexWriteCoordinator(redissonClient, indexProps),
                indexProps);
    }

    @Test
    void syncAnimesUpsertsPublishedAndDeletesUnavailableIds() throws Exception {
        AnimeIndexDocumentDTO published = AnimeIndexDocumentDTO.builder()
                .id(10L)
                .title("葬送的芙莉莲")
                .build();
        when(animeInternalClient.batchGetSearchDocuments(any())).thenReturn(ApiResponse.success(List.of(published)));
        when(interactionInternalClient.batchGetAnimeStats(any())).thenReturn(ApiResponse.success(List.of(
                AnimeStatsInternalDTO.builder().animeId(10L).favoriteCount(12).build())));
        when(elasticsearchClient.bulk(any(BulkRequest.class)))
                .thenReturn(BulkResponse.of(b -> b.took(5L).errors(false).items(List.of())));

        ManualSyncResultVO result = syncService.syncAnimes(List.of(10L, 20L, 10L));

        assertThat(result.requestedCount()).isEqualTo(2);
        assertThat(result.upsertedCount()).isEqualTo(1);
        assertThat(result.deletedCount()).isEqualTo(1);
        verify(windowBuffer).recordIfReindexing(List.of(10L, 20L));

        ArgumentCaptor<BulkRequest> captor = ArgumentCaptor.forClass(BulkRequest.class);
        verify(elasticsearchClient).bulk(captor.capture());
        assertThat(captor.getValue().operations()).hasSize(2);
        assertThat(captor.getValue().operations().get(0).isIndex()).isTrue();
        assertThat(captor.getValue().operations().get(1).isDelete()).isTrue();
    }

    @Test
    void syncStatsIgnoresDocumentMissing404ButFailsOnIndexNotFound404() throws Exception {
        when(interactionInternalClient.batchGetAnimeStats(any())).thenReturn(ApiResponse.success(List.of()));
        BulkResponse docMissingResponse = BulkResponse.of(b -> b
                .took(2L)
                .errors(true)
                .items(List.of(BulkResponseItem.of(i -> i
                        .operationType(OperationType.Update)
                        .index("yozora_animes")
                        .id("99")
                        .status(404)
                        .error(ErrorCause.of(e -> e.type("document_missing_exception").reason("missing")))))));
        when(elasticsearchClient.bulk(any(BulkRequest.class))).thenReturn(docMissingResponse);

        syncService.syncStats(List.of(99L));

        BulkResponse indexNotFoundResponse = BulkResponse.of(b -> b
                .took(2L)
                .errors(true)
                .items(List.of(BulkResponseItem.of(i -> i
                        .operationType(OperationType.Update)
                        .index("yozora_animes")
                        .id("99")
                        .status(404)
                        .error(ErrorCause.of(e -> e.type("index_not_found_exception").reason("no such index")))))));
        when(elasticsearchClient.bulk(any(BulkRequest.class))).thenReturn(indexNotFoundResponse);

        assertThatThrownBy(() -> syncService.syncStats(List.of(99L)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE);
    }
}
