package com.nep.yozora.search.common.model.doc;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Builder;

/**
 * 番剧标题联想 ES 投影文档模型（与 _source 投影字段严格一一对应，兼容 Jackson 3 FAIL_ON_NULL_FOR_PRIMITIVES）
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record AnimeSuggestionEsDoc(
        Long id,
        String title,
        String originalTitle,
        String coverObjectKey,
        Integer releaseYear,
        AnimeEsCategory category,
        Integer ratingCount,
        Double averageScore) {

    public static final List<String> SOURCE_FIELDS = List.of(
            "id", "title", "originalTitle", "coverObjectKey",
            "releaseYear", "category", "ratingCount", "averageScore");

    public int resolvedRatingCount() {
        return ratingCount != null ? ratingCount : 0;
    }

    public double resolvedAverageScore() {
        return averageScore != null ? averageScore : 0.0;
    }
}
