package com.nep.yozora.anime.catalog.model.vo;

import java.time.DayOfWeek;
import java.util.List;

import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.AnimeRegion;
import com.nep.yozora.anime.catalog.model.enums.AnimeSeason;
import com.nep.yozora.anime.catalog.model.enums.BroadcastStatus;

import lombok.Builder;

/**
 * C 端番剧列表卡片与放送日历条目视图
 */
@Builder
public record AnimeListVO(
        String id,
        String title,
        String originalTitle,
        String coverUrl,
        AnimeCategoryBriefVO category,
        List<AnimeTagBriefVO> tags,
        AnimeRegion region,
        Integer releaseYear,
        AnimeSeason releaseSeason,
        DayOfWeek broadcastWeekday,
        Integer totalEpisodes,
        Integer publishedEpisodeCount,
        BroadcastStatus broadcastStatus) {

    public static AnimeListVO of(Anime anime, String coverUrl, AnimeCategoryBriefVO category,
            List<AnimeTagBriefVO> tags, int publishedEpisodeCount) {
        return builder()
                .id(String.valueOf(anime.getId()))
                .title(anime.getTitle())
                .originalTitle(anime.getOriginalTitle())
                .coverUrl(coverUrl)
                .category(category)
                .tags(tags == null ? List.of() : tags)
                .region(anime.getRegion())
                .releaseYear(anime.getReleaseYear())
                .releaseSeason(anime.getReleaseSeason())
                .broadcastWeekday(anime.getBroadcastWeekday())
                .totalEpisodes(anime.getTotalEpisodes())
                .publishedEpisodeCount(publishedEpisodeCount)
                .broadcastStatus(anime.getBroadcastStatus())
                .build();
    }
}
