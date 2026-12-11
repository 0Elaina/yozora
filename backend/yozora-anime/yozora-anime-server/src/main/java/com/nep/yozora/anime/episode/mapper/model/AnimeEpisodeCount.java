package com.nep.yozora.anime.episode.mapper.model;

/**
 * 番剧已上架正片分集数聚合投影
 */
public record AnimeEpisodeCount(
        Long animeId,
        Integer publishedCount) {
}
