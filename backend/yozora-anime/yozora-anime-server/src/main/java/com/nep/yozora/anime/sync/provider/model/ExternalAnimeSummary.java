package com.nep.yozora.anime.sync.provider.model;

import java.time.DayOfWeek;
import java.time.LocalDate;

import lombok.Builder;

/**
 * 外部数据源候选番剧摘要（用于搜索结果与放送日历预览）
 */
@Builder
public record ExternalAnimeSummary(
        String externalId,
        String title,
        String originalTitle,
        String summary,
        String coverUrl,
        String platform,
        LocalDate releaseDate,
        DayOfWeek broadcastWeekday,
        Integer totalEpisodes,
        Double externalScore,
        String externalUrl) {
}
