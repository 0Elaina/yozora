package com.nep.yozora.interaction.stats.model.vo;

import java.time.LocalDate;

/**
 * 社区互动单日新增趋势项（UTC 自然日，仅计未删除记录）
 */
public record InteractionDailyTrendVO(
        LocalDate date,
        long danmakuCount,
        long reviewCount,
        long commentCount) {
}
