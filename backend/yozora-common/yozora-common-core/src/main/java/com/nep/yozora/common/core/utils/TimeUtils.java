package com.nep.yozora.common.core.utils;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.nep.yozora.common.core.response.DailyCountItem;

public final class TimeUtils {
    private TimeUtils() {
    }

    public static final DateTimeFormatter YEAR_MONTH_FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM");

    public static OffsetDateTime utcNow() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    public static LocalDate utcToday() {
        return LocalDate.now(ZoneOffset.UTC);
    }

    public static OffsetDateTime startOfUtcDay(LocalDate date) {
        return date.atStartOfDay().atOffset(ZoneOffset.UTC);
    }

    /**
     * 生成包含当天在内的近 days 个连续 UTC 自然日（升序）
     */
    public static List<LocalDate> recentUtcDates(int days) {
        return recentUtcDates(utcToday(), days);
    }

    /**
     * 生成以指定日期为终点的连续 days 个自然日（升序）
     */
    public static List<LocalDate> recentUtcDates(LocalDate endDate, int days) {
        if (endDate == null || days <= 0) {
            throw new IllegalArgumentException("统计天数必须大于 0 且截止日期不能为空");
        }
        LocalDate startDate = endDate.minusDays(days - 1L);
        List<LocalDate> dates = new ArrayList<>(days);
        for (int i = 0; i < days; i++) {
            dates.add(startDate.plusDays(i));
        }
        return List.copyOf(dates);
    }

    /**
     * 将数据库按日聚合结果转为日期到计数的映射（自动合并重复日期并忽略空项）
     */
    public static Map<LocalDate, Long> toDailyCountMap(Collection<DailyCountItem> items) {
        if (items == null || items.isEmpty()) {
            return Map.of();
        }
        Map<LocalDate, Long> result = new HashMap<>(items.size());
        for (DailyCountItem item : items) {
            if (item != null && item.date() != null) {
                result.merge(item.date(), item.count(), Long::sum);
            }
        }
        return result;
    }

    /**
     * 按连续日期列表补齐缺口日期为 0，返回升序完整的按日计数序列
     */
    public static List<DailyCountItem> fillDailyCounts(List<LocalDate> dates, Collection<DailyCountItem> items) {
        Map<LocalDate, Long> countMap = toDailyCountMap(items);
        return dates.stream()
                .map(date -> new DailyCountItem(date, countMap.getOrDefault(date, 0L)))
                .toList();
    }
}
