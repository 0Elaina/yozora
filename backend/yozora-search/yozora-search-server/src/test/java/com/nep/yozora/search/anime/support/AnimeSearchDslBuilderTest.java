package com.nep.yozora.search.anime.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.nep.yozora.anime.api.model.enums.AnimeRegion;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.search.anime.model.dto.AnimeSearchQuery;
import com.nep.yozora.search.anime.model.dto.AnimeSuggestQuery;
import com.nep.yozora.search.anime.model.enums.AnimeSearchSortBy;
import com.nep.yozora.search.config.properties.SearchIndexProperties;
import com.nep.yozora.search.config.properties.SearchScoringProperties;

import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.search.HighlighterEncoder;

class AnimeSearchDslBuilderTest {

    private final AnimeSearchDslBuilder dslBuilder = new AnimeSearchDslBuilder(
            new SearchIndexProperties("yozora_animes", 100, Duration.ofMinutes(30), Duration.ofDays(7), Duration.ofHours(1)),
            new SearchScoringProperties(5.0, 3.0, 2.0, 0.5, 5));

    @Test
    void resolveSortUsesRelevanceWithKeywordAndFallsBackToHotWithoutKeyword() {
        AnimeSearchQuery withKeyword = new AnimeSearchQuery();
        withKeyword.setKeyword("芙莉莲");
        assertThat(dslBuilder.resolveSort(withKeyword)).isEqualTo(AnimeSearchSortBy.RELEVANCE);

        AnimeSearchQuery emptyDefault = new AnimeSearchQuery();
        assertThat(dslBuilder.resolveSort(emptyDefault)).isEqualTo(AnimeSearchSortBy.HOT);

        AnimeSearchQuery emptyRelevance = new AnimeSearchQuery();
        emptyRelevance.setSort(AnimeSearchSortBy.RELEVANCE);
        assertThat(dslBuilder.resolveSort(emptyRelevance)).isEqualTo(AnimeSearchSortBy.HOT);
    }

    @Test
    void buildSearchRequestAttachesFiltersHighlightAndScoreThresholdScript() {
        AnimeSearchQuery query = new AnimeSearchQuery();
        query.setKeyword("  芙莉莲  ");
        query.setCategoryId(1L);
        query.setTagIds(List.of(10L, 11L, 10L));
        query.setYear(2023);
        query.setSeason(AnimeSeason.AUTUMN);
        query.setRegion(AnimeRegion.JAPAN);
        query.setBroadcastStatus(BroadcastStatus.FINISHED);
        query.setSort(AnimeSearchSortBy.SCORE);

        SearchRequest request = dslBuilder.buildSearchRequest(query, 20, 20);

        assertThat(request.index()).containsExactly("yozora_animes");
        assertThat(request.from()).isEqualTo(20);
        assertThat(request.size()).isEqualTo(20);
        // 1 category + 2 distinct tags + year + season + region + broadcastStatus = 7 filters
        assertThat(request.query().bool().filter()).hasSize(7);
        assertThat(request.highlight()).isNotNull();
        assertThat(request.highlight().encoder()).isEqualTo(HighlighterEncoder.Html);
        assertThat(request.sort()).hasSize(4);
        assertThat(request.sort().getFirst().isScript()).isTrue();
    }

    @Test
    void buildSearchRequestOmitsHighlightWhenKeywordBlank() {
        AnimeSearchQuery query = new AnimeSearchQuery();
        query.setKeyword("   ");
        query.setSort(AnimeSearchSortBy.LATEST);

        SearchRequest request = dslBuilder.buildSearchRequest(query, 0, 20);

        assertThat(request.highlight()).isNull();
        assertThat(request.sort()).hasSize(3);
    }

    @Test
    void buildSuggestRequestUsesSourceFilteringAndConfiguredLimit() {
        AnimeSuggestQuery query = new AnimeSuggestQuery();
        query.setKeyword("葬送");
        query.setLimit(6);

        SearchRequest request = dslBuilder.buildSuggestRequest(query);

        assertThat(request.size()).isEqualTo(6);
        assertThat(request.source().filter().includes()).contains("id", "title", "coverObjectKey", "averageScore");
    }
}
