package com.nep.yozora.search.common.model.doc;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.nep.yozora.search.config.properties.SearchRankingProperties;

import tools.jackson.databind.json.JsonMapper;

class EsProjectionDeserializationTest {

    // 使用 Jackson 3 默认严格配置（FAIL_ON_NULL_FOR_PRIMITIVES=true）验证真实 ES 投影反序列化
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void animeCardEsDocDeserializesProjectedJsonWithoutRatingSum() {
        String projectedJson = """
                {
                  "id": 1001,
                  "title": "葬送的芙莉莲",
                  "originalTitle": "葬送のフリーレン",
                  "coverObjectKey": "images/cover.webp",
                  "category": {"id": 1, "code": "tv", "name": "TV动画"},
                  "tags": [{"id": 10, "name": "奇幻"}],
                  "region": "JAPAN",
                  "releaseYear": 2023,
                  "releaseSeason": "AUTUMN",
                  "broadcastWeekday": "FRIDAY",
                  "totalEpisodes": 28,
                  "publishedEpisodeCount": 28,
                  "broadcastStatus": "FINISHED",
                  "favoriteCount": 128,
                  "danmakuCount": 356,
                  "ratingCount": 42,
                  "averageScore": 9.3,
                  "commentCount": 18,
                  "hotScore": 980.0
                }
                """;

        AnimeCardEsDoc doc = jsonMapper.readValue(projectedJson, AnimeCardEsDoc.class);

        assertThat(doc.id()).isEqualTo(1001L);
        assertThat(doc.resolvedFavoriteCount()).isEqualTo(128);
        assertThat(doc.resolvedRatingCount()).isEqualTo(42);
        assertThat(doc.resolvedAverageScore()).isEqualTo(9.3);
        assertThat(doc.resolvedHotScore()).isEqualTo(980.0);
    }

    @Test
    void animeSuggestionEsDocDeserializesProjectedJsonWithoutFullStats() {
        String projectedJson = """
                {
                  "id": 1001,
                  "title": "葬送的芙莉莲",
                  "originalTitle": "葬送のフリーレン",
                  "coverObjectKey": "images/cover.webp",
                  "releaseYear": 2023,
                  "category": {"id": 1, "code": "tv", "name": "TV动画"},
                  "ratingCount": 42,
                  "averageScore": 9.3
                }
                """;

        AnimeSuggestionEsDoc doc = jsonMapper.readValue(projectedJson, AnimeSuggestionEsDoc.class);

        assertThat(doc.id()).isEqualTo(1001L);
        assertThat(doc.title()).isEqualTo("葬送的芙莉莲");
        assertThat(doc.resolvedRatingCount()).isEqualTo(42);
        assertThat(doc.resolvedAverageScore()).isEqualTo(9.3);
    }

    @Test
    void searchRankingPropertiesClampsLimitsToPublicContractMax() {
        SearchRankingProperties props = new SearchRankingProperties(
                Duration.ofMinutes(5), Duration.ofMinutes(1), Duration.ofDays(30), 200, 150);

        assertThat(props.resolvedMaxLimit()).isEqualTo(SearchRankingProperties.MAX_LIMIT);
        assertThat(props.resolvedDefaultLimit()).isEqualTo(SearchRankingProperties.MAX_LIMIT);
    }
}
