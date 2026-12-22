package com.nep.yozora.anime.stats.model.dto;

/**
 * 分集状态与可播性聚合结果
 */
public record AnimeEpisodeStatsSummary(
        long totalEpisodes,
        long publishedEpisodes,
        long playableEpisodes) {

    public static AnimeEpisodeStatsSummary empty() {
        return new AnimeEpisodeStatsSummary(0L, 0L, 0L);
    }
}
