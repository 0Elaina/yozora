package com.nep.yozora.search.common.model.doc;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Builder;

/**
 * 番剧 Elasticsearch 索引文档模型（跨搜索与排行榜子域共享）
 * 日期与时间字段采用标准 ISO 字符串，兼顾 ES date 类型映射与跨 Jackson 版本序列化稳定性
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record AnimeEsDocument(
        Long id,
        String title,
        String originalTitle,
        List<String> aliases,
        String summary,
        String coverObjectKey,
        AnimeEsCategory category,
        List<Long> tagIds,
        List<String> tagNames,
        List<AnimeEsTag> tags,
        String studio,
        String region,
        String releaseDate,
        Integer releaseYear,
        String releaseSeason,
        String broadcastWeekday,
        Integer totalEpisodes,
        Integer publishedEpisodeCount,
        String broadcastStatus,
        int favoriteCount,
        int danmakuCount,
        int ratingCount,
        long ratingSum,
        double averageScore,
        int commentCount,
        double hotScore,
        String createdAt,
        String updatedAt) {
}
