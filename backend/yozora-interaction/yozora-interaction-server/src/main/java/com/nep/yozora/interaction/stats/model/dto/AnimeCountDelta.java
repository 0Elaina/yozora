package com.nep.yozora.interaction.stats.model.dto;

/**
 * 番剧统计批量计数变更增量
 */
public record AnimeCountDelta(
        Long animeId,
        int delta) {
}
