package com.nep.yozora.anime.catalog.model.vo;

import java.time.DayOfWeek;
import java.util.List;

/**
 * C 端放送日历单日分组视图
 */
public record AnimeCalendarDayVO(
        DayOfWeek weekday,
        List<AnimeListVO> items) {
}
