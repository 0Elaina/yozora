package com.nep.yozora.search.ranking.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.search.common.model.doc.AnimeCardEsDoc;
import com.nep.yozora.search.common.model.doc.AnimeEsCategory;
import com.nep.yozora.search.config.properties.SearchIndexProperties;
import com.nep.yozora.search.config.properties.SearchRankingProperties;
import com.nep.yozora.search.config.properties.SearchScoringProperties;
import com.nep.yozora.search.ranking.model.dto.AnimeRankingCacheSnapshot;
import com.nep.yozora.search.ranking.model.dto.AnimeRankingQuery;
import com.nep.yozora.search.ranking.model.enums.AnimeRankingType;
import com.nep.yozora.search.ranking.model.vo.AnimeRankingVO;
import com.nep.yozora.search.ranking.model.vo.RankingCacheEvictVO;
import com.nep.yozora.search.ranking.support.AnimeRankingCacheManager;
import com.nep.yozora.search.ranking.support.AnimeRankingDslBuilder;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.ErrorCause;
import co.elastic.clients.elasticsearch._types.ErrorResponse;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;

@ExtendWith(MockitoExtension.class)
class AnimeRankingServiceImplTest {

    @Mock
    private ElasticsearchClient elasticsearchClient;

    @Mock
    private AnimeRankingCacheManager cacheManager;

    @Mock
    private FileUrlResolver fileUrlResolver;

    private AnimeRankingServiceImpl rankingService;

    @BeforeEach
    void setUp() {
        SearchRankingProperties rankingProps = new SearchRankingProperties(
                Duration.ofMinutes(5), Duration.ofMinutes(1), Duration.ofDays(30), 50, 20);
        AnimeRankingDslBuilder dslBuilder = new AnimeRankingDslBuilder(
                new SearchIndexProperties("yozora_animes", 100, Duration.ofMinutes(30), Duration.ofDays(7), Duration.ofHours(1)),
                new SearchScoringProperties(5.0, 3.0, 2.0, 0.5, 3),
                rankingProps);
        rankingService = new AnimeRankingServiceImpl(
                elasticsearchClient, dslBuilder, cacheManager, rankingProps, fileUrlResolver);
    }

    @Test
    void getAnimeRankingReturnsSlicedCachedSnapshotWithoutCallingEs() throws Exception {
        OffsetDateTime cachedAt = OffsetDateTime.of(2026, 12, 21, 6, 0, 0, 0, ZoneOffset.UTC);
        AnimeCardEsDoc first = AnimeCardEsDoc.builder()
                .id(101L)
                .title("番剧一")
                .coverObjectKey("images/1.webp")
                .category(new AnimeEsCategory(1L, "tv", "TV动画"))
                .ratingCount(10)
                .averageScore(9.5)
                .hotScore(888.5)
                .build();
        AnimeCardEsDoc second = AnimeCardEsDoc.builder()
                .id(102L)
                .title("番剧二")
                .coverObjectKey("images/2.webp")
                .build();
        when(cacheManager.currentVersion()).thenReturn("gen2");
        when(cacheManager.getSnapshot("gen2", AnimeRankingType.HOT, null))
                .thenReturn(Optional.of(new AnimeRankingCacheSnapshot(cachedAt, List.of(first, second))));
        when(fileUrlResolver.resolvePublicUrl("images/1.webp")).thenReturn("http://cdn/1.webp");

        AnimeRankingQuery query = new AnimeRankingQuery();
        query.setLimit(1);

        AnimeRankingVO result = rankingService.getAnimeRanking(query);

        assertThat(result.type()).isEqualTo(AnimeRankingType.HOT);
        assertThat(result.updatedAt()).isEqualTo(cachedAt);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().rank()).isEqualTo(1);
        assertThat(result.items().getFirst().coverUrl()).isEqualTo("http://cdn/1.webp");
        assertThat(result.items().getFirst().averageScore().toPlainString()).isEqualTo("9.5");
        verify(elasticsearchClient, never()).search(any(SearchRequest.class), eq(AnimeCardEsDoc.class));
    }

    @Test
    void getAnimeRankingQueriesEsAndPopulatesCacheOnMiss() throws Exception {
        AnimeCardEsDoc doc = AnimeCardEsDoc.builder()
                .id(201L)
                .title("高分神作")
                .coverObjectKey("images/201.webp")
                .ratingCount(12)
                .averageScore(9.8)
                .build();
        Hit<AnimeCardEsDoc> hit = Hit.of(h -> h.index("yozora_animes").id("201").source(doc));
        SearchResponse<AnimeCardEsDoc> response = SearchResponse.of(r -> r
                .took(3L)
                .timedOut(false)
                .shards(s -> s.total(1).successful(1).skipped(0).failed(0))
                .hits(h -> h.hits(List.of(hit))));
        when(cacheManager.currentVersion()).thenReturn("gen1");
        when(cacheManager.getSnapshot("gen1", AnimeRankingType.SCORE, 5L)).thenReturn(Optional.empty());
        when(elasticsearchClient.search(any(SearchRequest.class), eq(AnimeCardEsDoc.class))).thenReturn(response);
        when(fileUrlResolver.resolvePublicUrl("images/201.webp")).thenReturn("http://cdn/201.webp");

        AnimeRankingQuery query = new AnimeRankingQuery();
        query.setType(AnimeRankingType.SCORE);
        query.setCategoryId(5L);
        query.setLimit(10);

        AnimeRankingVO result = rankingService.getAnimeRanking(query);

        assertThat(result.categoryId()).isEqualTo("5");
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().rank()).isEqualTo(1);
        verify(cacheManager).putSnapshot(eq("gen1"), eq(AnimeRankingType.SCORE), eq(5L), any());
    }

    @Test
    void getAnimeRankingReturnsEmptyWithoutCachingWhenIndexNotInitialized() throws Exception {
        ErrorResponse error = ErrorResponse.of(e -> e
                .status(404)
                .error(ErrorCause.of(c -> c.type("index_not_found_exception").reason("no such index"))));
        when(cacheManager.currentVersion()).thenReturn("init");
        when(cacheManager.getSnapshot("init", AnimeRankingType.AIRING, null)).thenReturn(Optional.empty());
        when(elasticsearchClient.search(any(SearchRequest.class), eq(AnimeCardEsDoc.class)))
                .thenThrow(new ElasticsearchException("search", error));

        AnimeRankingQuery query = new AnimeRankingQuery();
        query.setType(AnimeRankingType.AIRING);

        AnimeRankingVO result = rankingService.getAnimeRanking(query);

        assertThat(result.items()).isEmpty();
        verify(cacheManager, never()).putSnapshot(any(), any(), any(), any());
    }

    @Test
    void getAnimeRankingRejectsLimitBeyondConfiguredMaxAndEvictReturnsNewToken() {
        AnimeRankingQuery query = new AnimeRankingQuery();
        query.setLimit(80);

        assertThatThrownBy(() -> rankingService.getAnimeRanking(query))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.BAD_REQUEST);

        when(cacheManager.evictAll()).thenReturn("gen5");
        RankingCacheEvictVO evictVO = rankingService.evictRankingCache();
        assertThat(evictVO.cacheVersion()).isEqualTo("gen5");
        assertThat(evictVO.evictedAt()).isNotNull();
    }
}
