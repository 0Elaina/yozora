package com.nep.yozora.anime.stats.model.dto;

/**
 * 分类、标签与外部源映射统计汇总结果
 */
public record AnimeAuxStatsSummary(
        long totalCategories,
        long totalTags,
        long linkedExternalAnimes,
        long failedExternalSyncs) {

    public static AnimeAuxStatsSummary empty() {
        return new AnimeAuxStatsSummary(0L, 0L, 0L, 0L);
    }
}
