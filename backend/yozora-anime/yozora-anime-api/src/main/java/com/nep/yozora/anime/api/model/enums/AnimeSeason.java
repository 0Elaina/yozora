package com.nep.yozora.anime.api.model.enums;

import java.time.LocalDate;

/**
 * 番剧放送季度枚举
 */
public enum AnimeSeason {
    WINTER,
    SPRING,
    SUMMER,
    AUTUMN;

    /**
     * 按首播日期所属月份推导放送季度（1-3 冬、4-6 春、7-9 夏、10-12 秋）
     */
    public static AnimeSeason fromDate(LocalDate releaseDate) {
        if (releaseDate == null) {
            return null;
        }
        return switch (releaseDate.getMonthValue()) {
            case 1, 2, 3 -> WINTER;
            case 4, 5, 6 -> SPRING;
            case 7, 8, 9 -> SUMMER;
            default -> AUTUMN;
        };
    }
}
