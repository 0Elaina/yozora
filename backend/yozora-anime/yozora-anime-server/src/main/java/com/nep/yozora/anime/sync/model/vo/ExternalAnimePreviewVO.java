package com.nep.yozora.anime.sync.model.vo;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import com.nep.yozora.anime.api.model.enums.AnimeRegion;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;

import lombok.Builder;

/**
 * 外部源单部番剧完整预览视图（含分类建议、本地命中标签与分集列表预览）
 */
@Builder
public record ExternalAnimePreviewVO(
        ExternalSource source,
        String externalId,
        String externalUrl,
        String title,
        String originalTitle,
        List<String> aliases,
        String summary,
        String coverUrl,
        String platform,
        String suggestedCategoryCode,
        String studio,
        AnimeRegion region,
        LocalDate releaseDate,
        Integer releaseYear,
        AnimeSeason releaseSeason,
        DayOfWeek broadcastWeekday,
        Integer totalEpisodes,
        BroadcastStatus broadcastStatus,
        List<String> externalTags,
        List<String> matchedLocalTags,
        boolean imported,
        String localAnimeId,
        int episodeCount,
        List<ExternalEpisodePreviewVO> episodes) {
}
