package com.nep.yozora.search.anime.support;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.search.anime.model.dto.AnimeSearchQuery;
import com.nep.yozora.search.anime.model.dto.AnimeSuggestQuery;
import com.nep.yozora.search.anime.model.enums.AnimeSearchSortBy;
import com.nep.yozora.search.config.properties.SearchIndexProperties;
import com.nep.yozora.search.config.properties.SearchScoringProperties;

import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.ScriptLanguage;
import co.elastic.clients.elasticsearch._types.ScriptSortType;
import co.elastic.clients.elasticsearch._types.SortOptions;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.search.Highlight;
import co.elastic.clients.elasticsearch.core.search.HighlightField;
import co.elastic.clients.elasticsearch.core.search.HighlighterEncoder;
import co.elastic.clients.json.JsonData;
import co.elastic.clients.util.NamedValue;
import lombok.RequiredArgsConstructor;

/**
 * 番剧 ES 全文搜索与标题联想 DSL 构建器
 */
@Component
@RequiredArgsConstructor
public class AnimeSearchDslBuilder {

    private static final String RATING_TIER_SCRIPT = """
            if (doc['ratingCount'].size() == 0 || doc['ratingCount'].value <= 0) { return 0; }
            return doc['ratingCount'].value >= params.minRatingCount ? 2 : 1;
            """;

    private static final List<String> SUGGEST_SOURCE_FIELDS = List.of(
            "id", "title", "originalTitle", "coverObjectKey",
            "releaseYear", "category", "ratingCount", "averageScore");

    private final SearchIndexProperties indexProperties;
    private final SearchScoringProperties scoringProperties;

    /**
     * 解析最终生效排序方式（有关键词默认 RELEVANCE；无关键词默认 HOT 且自动降级 RELEVANCE）
     *
     * @param query 搜索参数
     * @return 生效排序枚举
     */
    public AnimeSearchSortBy resolveSort(AnimeSearchQuery query) {
        boolean hasKeyword = StringUtils.hasText(query.getKeyword());
        if (query.getSort() == null) {
            return hasKeyword ? AnimeSearchSortBy.RELEVANCE : AnimeSearchSortBy.HOT;
        }
        if (query.getSort() == AnimeSearchSortBy.RELEVANCE && !hasKeyword) {
            return AnimeSearchSortBy.HOT;
        }
        return query.getSort();
    }

    /**
     * 构建番剧全文搜索与多维筛选 ES 请求
     *
     * @param query 搜索参数
     * @param from  分页起始偏移
     * @param size  每页条数
     * @return ES SearchRequest
     */
    public SearchRequest buildSearchRequest(AnimeSearchQuery query, int from, int size) {
        String normalizedKeyword = StringUtils.hasText(query.getKeyword()) ? query.getKeyword().strip() : null;
        AnimeSearchSortBy effectiveSort = resolveSort(query);

        SearchRequest.Builder request = new SearchRequest.Builder()
                .index(indexProperties.animeAlias())
                .from(from)
                .size(size)
                .trackTotalHits(t -> t.enabled(true))
                .query(buildSearchQuery(normalizedKeyword, query))
                .sort(buildSortOptions(effectiveSort));

        if (normalizedKeyword != null) {
            request.highlight(buildHighlight());
        }
        return request.build();
    }

    /**
     * 构建番剧标题联想 ES 请求
     *
     * @param query 联想查询参数
     * @return ES SearchRequest
     */
    public SearchRequest buildSuggestRequest(AnimeSuggestQuery query) {
        String keyword = query.getKeyword().strip();
        Query suggestQuery = BoolQuery.of(b -> b
                .minimumShouldMatch("1")
                .should(s -> s.term(t -> t.field("title.keyword").value(keyword).boost(15.0f)))
                .should(s -> s.term(t -> t.field("originalTitle.keyword").value(keyword).boost(12.0f)))
                .should(s -> s.term(t -> t.field("aliases.keyword").value(keyword).boost(12.0f)))
                .should(s -> s.multiMatch(m -> m
                        .query(keyword)
                        .type(TextQueryType.BestFields)
                        .fields("title.suggest^6", "originalTitle.suggest^4", "aliases.suggest^4")))
                .should(s -> s.multiMatch(m -> m
                        .query(keyword)
                        .type(TextQueryType.BestFields)
                        .fields("title^5", "originalTitle^3", "aliases^3"))))
                ._toQuery();

        return SearchRequest.of(req -> req
                .index(indexProperties.animeAlias())
                .size(query.resolvedLimit())
                .source(src -> src.filter(f -> f.includes(SUGGEST_SOURCE_FIELDS)))
                .query(suggestQuery)
                .sort(SortOptions.of(s -> s.score(sc -> sc.order(SortOrder.Desc))),
                        SortOptions.of(s -> s.field(f -> f.field("hotScore").order(SortOrder.Desc))),
                        SortOptions.of(s -> s.field(f -> f.field("id").order(SortOrder.Desc)))));
    }

    private Query buildSearchQuery(String keyword, AnimeSearchQuery query) {
        BoolQuery.Builder bool = new BoolQuery.Builder();

        if (keyword != null) {
            bool.minimumShouldMatch("1")
                    .should(s -> s.term(t -> t.field("title.keyword").value(keyword).boost(12.0f)))
                    .should(s -> s.term(t -> t.field("originalTitle.keyword").value(keyword).boost(10.0f)))
                    .should(s -> s.term(t -> t.field("aliases.keyword").value(keyword).boost(10.0f)))
                    .should(s -> s.multiMatch(m -> m
                            .query(keyword)
                            .type(TextQueryType.BestFields)
                            .fields(
                                    "title^6",
                                    "originalTitle^4",
                                    "aliases^4",
                                    "studio^3",
                                    "tagNames^2.5",
                                    "category.name^2",
                                    "summary^1")))
                    .should(s -> s.multiMatch(m -> m
                            .query(keyword)
                            .type(TextQueryType.PhrasePrefix)
                            .fields("title^5", "originalTitle^3", "aliases^3")));
        }

        if (query.getCategoryId() != null) {
            bool.filter(f -> f.term(t -> t.field("category.id").value(query.getCategoryId())));
        }
        if (query.getTagIds() != null && !query.getTagIds().isEmpty()) {
            query.getTagIds().stream()
                    .distinct()
                    .forEach(tagId -> bool.filter(f -> f.term(t -> t.field("tagIds").value(tagId))));
        }
        if (query.getYear() != null) {
            bool.filter(f -> f.term(t -> t.field("releaseYear").value(query.getYear())));
        }
        if (query.getSeason() != null) {
            bool.filter(f -> f.term(t -> t.field("releaseSeason").value(query.getSeason().name())));
        }
        if (query.getRegion() != null) {
            bool.filter(f -> f.term(t -> t.field("region").value(query.getRegion().name())));
        }
        if (query.getBroadcastStatus() != null) {
            bool.filter(f -> f.term(t -> t.field("broadcastStatus").value(query.getBroadcastStatus().name())));
        }

        return bool.build()._toQuery();
    }

    private List<SortOptions> buildSortOptions(AnimeSearchSortBy sortBy) {
        List<SortOptions> sorts = new ArrayList<>();
        switch (sortBy) {
            case RELEVANCE -> {
                sorts.add(SortOptions.of(s -> s.score(sc -> sc.order(SortOrder.Desc))));
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("hotScore").order(SortOrder.Desc))));
            }
            case HOT -> {
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("hotScore").order(SortOrder.Desc))));
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("favoriteCount").order(SortOrder.Desc))));
            }
            case SCORE -> {
                int minRatingCount = scoringProperties.resolvedMinRatingCount();
                sorts.add(SortOptions.of(s -> s.script(sc -> sc
                        .type(ScriptSortType.Number)
                        .order(SortOrder.Desc)
                        .script(script -> script
                                .lang(ScriptLanguage.Painless)
                                .source(src -> src.scriptString(RATING_TIER_SCRIPT))
                                .params("minRatingCount", JsonData.of(minRatingCount))))));
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("averageScore").order(SortOrder.Desc))));
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("ratingCount").order(SortOrder.Desc))));
            }
            case LATEST -> {
                sorts.add(SortOptions.of(s -> s.field(f -> f
                        .field("releaseDate")
                        .order(SortOrder.Desc)
                        .missing(FieldValue.of("_last")))));
                sorts.add(SortOptions.of(s -> s.field(f -> f
                        .field("releaseYear")
                        .order(SortOrder.Desc)
                        .missing(FieldValue.of("_last")))));
            }
            case NEWEST -> sorts.add(SortOptions.of(s -> s.field(f -> f
                    .field("createdAt")
                    .order(SortOrder.Desc)
                    .missing(FieldValue.of("_last")))));
        }
        sorts.add(SortOptions.of(s -> s.field(f -> f.field("id").order(SortOrder.Desc))));
        return sorts;
    }

    private Highlight buildHighlight() {
        HighlightField fullField = HighlightField.of(f -> f.numberOfFragments(0));
        HighlightField singleFragment = HighlightField.of(f -> f.numberOfFragments(1));
        HighlightField summaryFragment = HighlightField.of(f -> f.fragmentSize(120).numberOfFragments(1));

        return Highlight.of(h -> h
                .encoder(HighlighterEncoder.Html)
                .preTags("<mark>")
                .postTags("</mark>")
                .fields(
                        NamedValue.of("title", fullField),
                        NamedValue.of("originalTitle", fullField),
                        NamedValue.of("aliases", singleFragment),
                        NamedValue.of("studio", fullField),
                        NamedValue.of("summary", summaryFragment)));
    }
}
