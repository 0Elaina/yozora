package com.nep.yozora.search.ranking.support;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.search.config.properties.SearchIndexProperties;
import com.nep.yozora.search.config.properties.SearchRankingProperties;
import com.nep.yozora.search.config.properties.SearchScoringProperties;
import com.nep.yozora.search.ranking.model.enums.AnimeRankingType;

import co.elastic.clients.elasticsearch._types.SortOptions;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import lombok.RequiredArgsConstructor;

/**
 * 番剧多维度排行榜 ES 查询 DSL 构建器
 */
@Component
@RequiredArgsConstructor
public class AnimeRankingDslBuilder {

    private static final List<String> RANKING_SOURCE_FIELDS = List.of(
            "id", "title", "originalTitle", "coverObjectKey",
            "category", "tags", "region", "releaseYear", "releaseSeason",
            "broadcastWeekday", "totalEpisodes", "publishedEpisodeCount", "broadcastStatus",
            "favoriteCount", "danmakuCount", "ratingCount", "averageScore", "commentCount", "hotScore");

    private final SearchIndexProperties indexProperties;
    private final SearchScoringProperties scoringProperties;
    private final SearchRankingProperties rankingProperties;

    /**
     * 构建指定维度与可选分类的 Top N 榜单 ES 查询请求（固定按配置 maxLimit 拉取完整快照供缓存切片复用）
     *
     * @param type       榜单类型
     * @param categoryId 可选主分类 ID
     * @return ES SearchRequest
     */
    public SearchRequest buildRankingRequest(AnimeRankingType type, Long categoryId) {
        return SearchRequest.of(req -> req
                .index(indexProperties.animeAlias())
                .size(rankingProperties.resolvedMaxLimit())
                .trackTotalHits(t -> t.enabled(false))
                .source(src -> src.filter(f -> f.includes(RANKING_SOURCE_FIELDS)))
                .query(buildFilterQuery(type, categoryId))
                .sort(buildSortOptions(type)));
    }

    private Query buildFilterQuery(AnimeRankingType type, Long categoryId) {
        BoolQuery.Builder bool = new BoolQuery.Builder();
        if (categoryId != null) {
            bool.filter(f -> f.term(t -> t.field("category.id").value(categoryId)));
        }
        if (type == AnimeRankingType.AIRING) {
            bool.filter(f -> f.term(t -> t.field("broadcastStatus").value(BroadcastStatus.AIRING.name())));
        } else if (type == AnimeRankingType.SCORE) {
            long minRatingCount = scoringProperties.resolvedMinRatingCount();
            bool.filter(f -> f.range(r -> r.longNumber(n -> n.field("ratingCount").gte(minRatingCount))));
        }
        return bool.build()._toQuery();
    }

    private List<SortOptions> buildSortOptions(AnimeRankingType type) {
        List<SortOptions> sorts = new ArrayList<>();
        switch (type) {
            case HOT, AIRING -> {
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("hotScore").order(SortOrder.Desc))));
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("favoriteCount").order(SortOrder.Desc))));
            }
            case SCORE -> {
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("averageScore").order(SortOrder.Desc))));
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("ratingCount").order(SortOrder.Desc))));
            }
            case FAVORITE -> {
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("favoriteCount").order(SortOrder.Desc))));
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("hotScore").order(SortOrder.Desc))));
            }
            case DANMAKU -> {
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("danmakuCount").order(SortOrder.Desc))));
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("hotScore").order(SortOrder.Desc))));
            }
        }
        sorts.add(SortOptions.of(s -> s.field(f -> f.field("id").order(SortOrder.Desc))));
        return sorts;
    }
}
