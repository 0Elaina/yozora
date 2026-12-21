package com.nep.yozora.search.anime.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.config.properties.SearchIndexProperties;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.indices.ElasticsearchIndicesClient;
import co.elastic.clients.elasticsearch.indices.GetAliasResponse;
import co.elastic.clients.elasticsearch.indices.UpdateAliasesRequest;
import co.elastic.clients.elasticsearch.indices.UpdateAliasesResponse;
import co.elastic.clients.elasticsearch.indices.get_alias.IndexAliases;
import co.elastic.clients.transport.endpoints.BooleanResponse;

@ExtendWith(MockitoExtension.class)
class AnimeIndexManagerTest {

    @Mock
    private ElasticsearchClient elasticsearchClient;

    @Mock
    private ElasticsearchIndicesClient indicesClient;

    @Mock
    private RedisHelper redisHelper;

    private AnimeIndexManager indexManager;

    @BeforeEach
    void setUp() {
        when(elasticsearchClient.indices()).thenReturn(indicesClient);
        SearchIndexProperties props = new SearchIndexProperties(
                "yozora_animes", 100, Duration.ofMinutes(30), Duration.ofDays(7), Duration.ofHours(1));
        indexManager = new AnimeIndexManager(elasticsearchClient, props, redisHelper, new AnimeIndexWriteCoordinator());
    }

    @Test
    @SuppressWarnings("unchecked")
    void deleteUnaliasedIndexQuietlySkipsWhenAliasPointsToTarget() throws Exception {
        when(indicesClient.existsAlias(any(Function.class))).thenReturn(new BooleanResponse(true));
        GetAliasResponse aliasResponse = GetAliasResponse.of(b -> b.aliases(
                Map.of("yozora_animes_new", mock(IndexAliases.class))));
        when(indicesClient.getAlias(any(Function.class))).thenReturn(aliasResponse);

        indexManager.deleteUnaliasedIndexQuietly("yozora_animes_new");

        verify(indicesClient, never()).delete(any(Function.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void deleteUnaliasedIndexQuietlyPreservesIndexWhenAliasStatusUnverifiable() throws Exception {
        when(indicesClient.existsAlias(any(Function.class))).thenThrow(new IOException("timeout"));

        indexManager.deleteUnaliasedIndexQuietly("yozora_animes_new");

        verify(indicesClient, never()).delete(any(Function.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void deleteUnaliasedIndexQuietlyDeletesWhenConfirmedUnaliased() throws Exception {
        when(indicesClient.existsAlias(any(Function.class))).thenReturn(new BooleanResponse(true));
        GetAliasResponse aliasResponse = GetAliasResponse.of(b -> b.aliases(
                Map.of("yozora_animes_active", mock(IndexAliases.class))));
        when(indicesClient.getAlias(any(Function.class))).thenReturn(aliasResponse);

        indexManager.deleteUnaliasedIndexQuietly("yozora_animes_orphan");

        verify(indicesClient).delete(any(Function.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void switchAliasFailsWhenUpdateNotAcknowledgedOrBindingMismatch() throws Exception {
        when(indicesClient.existsAlias(any(Function.class))).thenReturn(new BooleanResponse(true));
        GetAliasResponse beforeResponse = GetAliasResponse.of(b -> b.aliases(
                Map.of("yozora_animes_old", mock(IndexAliases.class))));
        when(indicesClient.getAlias(any(Function.class))).thenReturn(beforeResponse);
        when(indicesClient.updateAliases(any(UpdateAliasesRequest.class)))
                .thenReturn(UpdateAliasesResponse.of(b -> b.acknowledged(false)));

        assertThatThrownBy(() -> indexManager.switchAlias("yozora_animes_new"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE);

        // 响应 acknowledged=true 但最终回查仍未切换成功时同样拒绝返回待删旧索引
        when(indicesClient.updateAliases(any(UpdateAliasesRequest.class)))
                .thenReturn(UpdateAliasesResponse.of(b -> b.acknowledged(true)));
        assertThatThrownBy(() -> indexManager.switchAlias("yozora_animes_new"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE);
    }

    @Test
    @SuppressWarnings("unchecked")
    void switchAliasReturnsOldIndicesOnlyAfterVerifyingFinalBinding() throws Exception {
        when(indicesClient.existsAlias(any(Function.class))).thenReturn(new BooleanResponse(true));
        GetAliasResponse beforeResponse = GetAliasResponse.of(b -> b.aliases(
                Map.of("yozora_animes_old", mock(IndexAliases.class))));
        GetAliasResponse afterResponse = GetAliasResponse.of(b -> b.aliases(
                Map.of("yozora_animes_new", mock(IndexAliases.class))));
        when(indicesClient.getAlias(any(Function.class))).thenReturn(beforeResponse, afterResponse);
        when(indicesClient.updateAliases(any(UpdateAliasesRequest.class)))
                .thenReturn(UpdateAliasesResponse.of(b -> b.acknowledged(true)));

        List<String> oldIndices = indexManager.switchAlias("yozora_animes_new");

        assertThat(oldIndices).containsExactly("yozora_animes_old");
    }
}
