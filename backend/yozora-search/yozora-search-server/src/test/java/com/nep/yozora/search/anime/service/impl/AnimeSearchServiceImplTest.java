package com.nep.yozora.search.anime.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.search.common.model.doc.AnimeEsCategory;
import com.nep.yozora.search.common.model.doc.AnimeEsDocument;
import com.nep.yozora.search.common.model.doc.AnimeEsTag;
import com.nep.yozora.search.common.model.doc.AnimeSuggestionEsDoc;
import com.nep.yozora.search.anime.model.dto.AnimeSearchQuery;
import com.nep.yozora.search.anime.model.dto.AnimeSuggestQuery;
import com.nep.yozora.search.anime.model.vo.AnimeSearchItemVO;
import com.nep.yozora.search.anime.model.vo.AnimeSuggestionVO;
import com.nep.yozora.search.anime.support.AnimeSearchDslBuilder;
import com.nep.yozora.search.config.properties.SearchIndexProperties;
import com.nep.yozora.search.config.properties.SearchScoringProperties;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.ErrorCause;
import co.elastic.clients.elasticsearch._types.ErrorResponse;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.elasticsearch.core.search.TotalHitsRelation;

@ExtendWith(MockitoExtension.class)
class AnimeSearchServiceImplTest {

    @Mock
    private ElasticsearchClient elasticsearchClient;

    @Mock
    private FileUrlResolver fileUrlResolver;

    private AnimeSearchServiceImpl searchService;

    @BeforeEach
    void setUp() {
        AnimeSearchDslBuilder dslBuilder = new AnimeSearchDslBuilder(
                new SearchIndexProperties("yozora_animes", 100, Duration.ofMinutes(30), Duration.ofDays(7), Duration.ofHours(1)),
                new SearchScoringProperties(5.0, 3.0, 2.0, 0.5, 3));
        searchService = new AnimeSearchServiceImpl(elasticsearchClient, dslBuilder, fileUrlResolver);
    }

    @Test
    void searchAnimesResolvesNullPageAndSizeToDefaults() throws Exception {
        SearchResponse<AnimeEsDocument> emptyResponse = SearchResponse.of(r -> r
                .took(1L)
                .timedOut(false)
                .shards(s -> s.total(1).successful(1).skipped(0).failed(0))
                .hits(h -> h.total(t -> t.value(0L).relation(TotalHitsRelation.Eq)).hits(List.of())));
        when(elasticsearchClient.search(any(SearchRequest.class), eq(AnimeEsDocument.class)))
                .thenReturn(emptyResponse);

        AnimeSearchQuery query = new AnimeSearchQuery();
        query.setPage(null);
        query.setSize(null);

        PageResult<AnimeSearchItemVO> result = searchService.searchAnimes(query);

        assertThat(result.page()).isEqualTo(1L);
        assertThat(result.size()).isEqualTo(20L);
        assertThat(result.items()).isEmpty();
    }

    @Test
    void searchAnimesRejectsDeepPaginationBeyondMaxWindow() {
        AnimeSearchQuery query = new AnimeSearchQuery();
        query.setPage(101L);
        query.setSize(100L);

        assertThatThrownBy(() -> searchService.searchAnimes(query))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.BAD_REQUEST);
    }

    @Test
    void searchAnimesReturnsEmptyPageWhenIndexNotInitialized() throws Exception {
        ErrorResponse error = ErrorResponse.of(e -> e
                .status(404)
                .error(ErrorCause.of(c -> c.type("index_not_found_exception").reason("no such index"))));
        when(elasticsearchClient.search(any(SearchRequest.class), eq(AnimeEsDocument.class)))
                .thenThrow(new ElasticsearchException("search", error));

        AnimeSearchQuery query = new AnimeSearchQuery();
        query.setKeyword("芙莉莲");
        PageResult<AnimeSearchItemVO> result = searchService.searchAnimes(query);

        assertThat(result.items()).isEmpty();
        assertThat(result.total()).isZero();
    }

    @Test
    void searchAnimesAndSuggestMapCoverUrlScoreAndHighlights() throws Exception {
        AnimeEsDocument doc = AnimeEsDocument.builder()
                .id(1001L)
                .title("葬送的芙莉莲")
                .originalTitle("葬送のフリーレン")
                .coverObjectKey("images/cover.webp")
                .category(new AnimeEsCategory(1L, "tv", "TV动画"))
                .tags(List.of(new AnimeEsTag(10L, "奇幻")))
                .releaseYear(2023)
                .publishedEpisodeCount(28)
                .favoriteCount(120)
                .ratingCount(10)
                .averageScore(9.6)
                .build();
        Hit<AnimeEsDocument> hit = Hit.of(h -> h
                .index("yozora_animes")
                .id("1001")
                .source(doc)
                .highlight(Map.of("title", List.of("葬送的<mark>芙莉莲</mark>"))));
        SearchResponse<AnimeEsDocument> response = SearchResponse.of(r -> r
                .took(4L)
                .timedOut(false)
                .shards(s -> s.total(1).successful(1).skipped(0).failed(0))
                .hits(h -> h
                        .total(t -> t.value(1L).relation(TotalHitsRelation.Eq))
                        .hits(List.of(hit))));
        when(elasticsearchClient.search(any(SearchRequest.class), eq(AnimeEsDocument.class))).thenReturn(response);
        when(fileUrlResolver.resolvePublicUrl("images/cover.webp")).thenReturn("http://localhost:9000/yozora-public/images/cover.webp");

        AnimeSearchQuery searchQuery = new AnimeSearchQuery();
        searchQuery.setKeyword("芙莉莲");
        PageResult<AnimeSearchItemVO> page = searchService.searchAnimes(searchQuery);

        assertThat(page.total()).isEqualTo(1L);
        AnimeSearchItemVO item = page.items().getFirst();
        assertThat(item.id()).isEqualTo("1001");
        assertThat(item.coverUrl()).isEqualTo("http://localhost:9000/yozora-public/images/cover.webp");
        assertThat(item.averageScore().toPlainString()).isEqualTo("9.6");
        assertThat(item.highlights().title()).isEqualTo("葬送的<mark>芙莉莲</mark>");

        AnimeSuggestionEsDoc suggestDoc = AnimeSuggestionEsDoc.builder()
                .id(1001L)
                .title("葬送的芙莉莲")
                .originalTitle("葬送のフリーレン")
                .coverObjectKey("images/cover.webp")
                .releaseYear(2023)
                .category(new AnimeEsCategory(1L, "tv", "TV动画"))
                .ratingCount(10)
                .averageScore(9.6)
                .build();
        Hit<AnimeSuggestionEsDoc> suggestHit = Hit.of(h -> h
                .index("yozora_animes")
                .id("1001")
                .source(suggestDoc));
        SearchResponse<AnimeSuggestionEsDoc> suggestResponse = SearchResponse.of(r -> r
                .took(2L)
                .timedOut(false)
                .shards(s -> s.total(1).successful(1).skipped(0).failed(0))
                .hits(h -> h.hits(List.of(suggestHit))));
        when(elasticsearchClient.search(any(SearchRequest.class), eq(AnimeSuggestionEsDoc.class)))
                .thenReturn(suggestResponse);

        AnimeSuggestQuery suggestQuery = new AnimeSuggestQuery();
        suggestQuery.setKeyword("葬送");
        List<AnimeSuggestionVO> suggestions = searchService.suggestAnimes(suggestQuery);
        assertThat(suggestions).hasSize(1);
        assertThat(suggestions.getFirst().categoryName()).isEqualTo("TV动画");
        assertThat(suggestions.getFirst().averageScore().toPlainString()).isEqualTo("9.6");
    }
}
