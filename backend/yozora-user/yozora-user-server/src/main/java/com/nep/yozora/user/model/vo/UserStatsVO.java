package com.nep.yozora.user.model.vo;

import java.util.List;

import com.nep.yozora.common.core.response.DailyCountItem;

/**
 * 管理端普通用户概览统计响应视图
 */
public record UserStatsVO(
        long totalUsers,
        long activeUsers,
        long bannedUsers,
        long disabledUsers,
        long todayNewUsers,
        long rangeNewUsers,
        int days,
        List<DailyCountItem> dailyRegistrations) {
}
