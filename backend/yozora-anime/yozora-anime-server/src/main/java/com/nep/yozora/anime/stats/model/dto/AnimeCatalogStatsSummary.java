package com.nep.yozora.anime.stats.model.dto;

/**
 * 番剧主表状态聚合结果
 */
public record AnimeCatalogStatsSummary(
        long totalAnimes,
        long publishedAnimes,
        long draftAnimes,
        long offlineAnimes,
        long airingAnimes) {

    public static AnimeCatalogStatsSummary empty() {
        return new AnimeCatalogStatsSummary(0L, 0L, 0L, 0L, 0L);
    }
}
