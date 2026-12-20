package com.nep.yozora.interaction.stats.model.dto;

/**
 * 番剧统计批量评分聚合变更增量
 */
public record AnimeRatingDelta(
        Long animeId,
        int countDelta,
        long scoreSumDelta) {
}
