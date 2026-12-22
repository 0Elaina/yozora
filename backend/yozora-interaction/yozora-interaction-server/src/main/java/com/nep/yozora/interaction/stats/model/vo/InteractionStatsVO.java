package com.nep.yozora.interaction.stats.model.vo;

import java.util.List;

/**
 * 管理端社区互动概览与近 N 天趋势统计视图
 */
public record InteractionStatsVO(
        long totalFavorites,
        long normalDanmakus,
        long hiddenDanmakus,
        long normalReviews,
        long blockedReviews,
        long normalComments,
        long blockedComments,
        int days,
        List<InteractionDailyTrendVO> dailyTrends) {
}
