package com.nep.yozora.search.ranking.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.nep.yozora.search.config.properties.SearchIndexProperties;
import com.nep.yozora.search.config.properties.SearchRankingProperties;
import com.nep.yozora.search.config.properties.SearchScoringProperties;
import com.nep.yozora.search.ranking.model.enums.AnimeRankingType;

import co.elastic.clients.elasticsearch.core.SearchRequest;

class AnimeRankingDslBuilderTest {

    private final AnimeRankingDslBuilder dslBuilder = new AnimeRankingDslBuilder(
            new SearchIndexProperties("yozora_animes", 100, Duration.ofMinutes(30), Duration.ofDays(7), Duration.ofHours(1)),
            new SearchScoringProperties(5.0, 3.0, 2.0, 0.5, 5),
            new SearchRankingProperties(Duration.ofMinutes(5), Duration.ofMinutes(1), Duration.ofDays(30), 100, 20));

    @Test
    void buildScoreRankingAppliesStrictMinRatingCountFilterAndScoreSort() {
        SearchRequest request = dslBuilder.buildRankingRequest(AnimeRankingType.SCORE, 10L);

        assertThat(request.index()).containsExactly("yozora_animes");
        assertThat(request.size()).isEqualTo(100);
        assertThat(request.trackTotalHits().enabled()).isFalse();
        assertThat(request.source().filter().includes()).doesNotContain("summary", "aliases");
        // category.id + ratingCount >= 5
        assertThat(request.query().bool().filter()).hasSize(2);
        assertThat(request.query().bool().filter().get(1).isRange()).isTrue();
        assertThat(request.query().bool().filter().get(1).range().longNumber().gte()).isEqualTo(5L);
        assertThat(request.sort().get(0).field().field()).isEqualTo("averageScore");
        assertThat(request.sort().get(1).field().field()).isEqualTo("ratingCount");
        assertThat(request.sort().get(2).field().field()).isEqualTo("id");
    }

    @Test
    void buildAiringFavoriteAndDanmakuRankingsUseExpectedFiltersAndSorts() {
        SearchRequest airing = dslBuilder.buildRankingRequest(AnimeRankingType.AIRING, null);
        assertThat(airing.query().bool().filter()).hasSize(1);
        assertThat(airing.query().bool().filter().getFirst().term().field()).isEqualTo("broadcastStatus");
        assertThat(airing.sort().getFirst().field().field()).isEqualTo("hotScore");

        SearchRequest favorite = dslBuilder.buildRankingRequest(AnimeRankingType.FAVORITE, null);
        assertThat(favorite.query().bool().filter()).isEmpty();
        assertThat(favorite.sort().getFirst().field().field()).isEqualTo("favoriteCount");

        SearchRequest danmaku = dslBuilder.buildRankingRequest(AnimeRankingType.DANMAKU, null);
        assertThat(danmaku.sort().getFirst().field().field()).isEqualTo("danmakuCount");
    }
}
