package com.nep.yozora.interaction.stats.model.dto;

/**
 * 社区互动总量与治理状态聚合结果
 */
public record InteractionStatsSummary(
        long totalFavorites,
        long normalDanmakus,
        long hiddenDanmakus,
        long normalReviews,
        long blockedReviews,
        long normalComments,
        long blockedComments) {

    public static InteractionStatsSummary empty() {
        return new InteractionStatsSummary(0L, 0L, 0L, 0L, 0L, 0L, 0L);
    }
}
