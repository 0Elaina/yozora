package com.nep.yozora.anime.stats.model.vo;

/**
 * 管理端番剧目录、分集与外源同步概览统计视图
 */
public record AnimeStatsVO(
        long totalAnimes,
        long publishedAnimes,
        long draftAnimes,
        long offlineAnimes,
        long airingAnimes,
        long totalEpisodes,
        long publishedEpisodes,
        long playableEpisodes,
        long totalCategories,
        long totalTags,
        long linkedExternalAnimes,
        long failedExternalSyncs) {
}
