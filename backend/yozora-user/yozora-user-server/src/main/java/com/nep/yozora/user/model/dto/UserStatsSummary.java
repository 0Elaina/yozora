package com.nep.yozora.user.model.dto;

/**
 * 普通用户总量与状态分布统计结果（仅统计 USER 端账号）
 */
public record UserStatsSummary(
        long totalUsers,
        long activeUsers,
        long bannedUsers,
        long disabledUsers) {

    public static UserStatsSummary empty() {
        return new UserStatsSummary(0L, 0L, 0L, 0L);
    }
}
