package com.nep.yozora.user.model.dto;

/**
 * 普通用户多维统计汇总结果（仅统计 USER 端账号）
 */
public record UserStatsSummary(
        long totalUsers,
        long activeUsers,
        long bannedUsers,
        long disabledUsers,
        long todayNewUsers,
        long rangeNewUsers) {

    public static UserStatsSummary empty() {
        return new UserStatsSummary(0L, 0L, 0L, 0L, 0L, 0L);
    }
}
