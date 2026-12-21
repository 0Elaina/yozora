package com.nep.yozora.anime.sync.provider.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import com.nep.yozora.anime.api.model.enums.AnimeRegion;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;

import lombok.Builder;

/**
 * 外部数据源标准化番剧详情
 */
@Builder
public record ExternalAnimeDetail(
        String externalId,
        String externalUrl,
        String title,
        String originalTitle,
        List<String> aliases,
        String summary,
        String coverUrl,
        String platform,
        String studio,
        AnimeRegion region,
        LocalDate releaseDate,
        Integer releaseYear,
        AnimeSeason releaseSeason,
        DayOfWeek broadcastWeekday,
        Integer totalEpisodes,
        BroadcastStatus broadcastStatus,
        List<ExternalTagItem> tags) {
}
