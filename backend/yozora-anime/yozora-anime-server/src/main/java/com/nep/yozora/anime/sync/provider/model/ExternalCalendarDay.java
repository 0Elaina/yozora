package com.nep.yozora.anime.sync.provider.model;

import java.time.DayOfWeek;
import java.util.List;

/**
 * 外部数据源单日放送表分组
 */
public record ExternalCalendarDay(
        DayOfWeek weekday,
        List<ExternalAnimeSummary> items) {
}
