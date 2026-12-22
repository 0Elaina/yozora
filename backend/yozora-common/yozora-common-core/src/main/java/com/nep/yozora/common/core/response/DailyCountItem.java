package com.nep.yozora.common.core.response;

import java.time.LocalDate;

/**
 * 通用按日聚合计数项（日期采用 UTC 自然日）
 */
public record DailyCountItem(LocalDate date, long count) {
}
