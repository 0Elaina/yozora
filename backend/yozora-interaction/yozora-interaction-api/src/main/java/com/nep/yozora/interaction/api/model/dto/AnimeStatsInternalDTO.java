package com.nep.yozora.interaction.api.model.dto;

import lombok.Builder;

/**
 * 番剧互动统计内部快照
 */
@Builder
public record AnimeStatsInternalDTO(
        Long animeId,
        int favoriteCount,
        int danmakuCount,
        int ratingCount,
        long ratingSum,
        int commentCount) {
}
