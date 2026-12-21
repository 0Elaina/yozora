package com.nep.yozora.search.common.model.doc;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Builder;

/**
 * 番剧卡片 ES 投影文档模型（与 _source 投影字段严格一一对应，兼容 Jackson 3 FAIL_ON_NULL_FOR_PRIMITIVES）
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record AnimeCardEsDoc(
        Long id,
        String title,
        String originalTitle,
        String coverObjectKey,
        AnimeEsCategory category,
        List<AnimeEsTag> tags,
        String region,
        Integer releaseYear,
        String releaseSeason,
        String broadcastWeekday,
        Integer totalEpisodes,
        Integer publishedEpisodeCount,
        String broadcastStatus,
        Integer favoriteCount,
        Integer danmakuCount,
        Integer ratingCount,
        Double averageScore,
        Integer commentCount,
        Double hotScore) {

    public static final List<String> SOURCE_FIELDS = List.of(
            "id", "title", "originalTitle", "coverObjectKey",
            "category", "tags", "region", "releaseYear", "releaseSeason",
            "broadcastWeekday", "totalEpisodes", "publishedEpisodeCount", "broadcastStatus",
            "favoriteCount", "danmakuCount", "ratingCount", "averageScore", "commentCount", "hotScore");

    public int resolvedFavoriteCount() {
        return favoriteCount != null ? favoriteCount : 0;
    }

    public int resolvedDanmakuCount() {
        return danmakuCount != null ? danmakuCount : 0;
    }

    public int resolvedRatingCount() {
        return ratingCount != null ? ratingCount : 0;
    }

    public double resolvedAverageScore() {
        return averageScore != null ? averageScore : 0.0;
    }

    public int resolvedCommentCount() {
        return commentCount != null ? commentCount : 0;
    }

    public double resolvedHotScore() {
        return hotScore != null ? hotScore : 0.0;
    }
}
