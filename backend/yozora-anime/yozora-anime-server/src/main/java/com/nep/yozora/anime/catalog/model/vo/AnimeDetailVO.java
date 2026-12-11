package com.nep.yozora.anime.catalog.model.vo;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.AnimeRegion;
import com.nep.yozora.anime.catalog.model.enums.AnimeSeason;
import com.nep.yozora.anime.catalog.model.enums.BroadcastStatus;

import lombok.Builder;

/**
 * C 端番剧详情页视图
 */
@Builder
public record AnimeDetailVO(
        String id,
        String title,
        String originalTitle,
        List<String> aliases,
        String summary,
        String coverUrl,
        String bannerUrl,
        AnimeCategoryBriefVO category,
        List<AnimeTagBriefVO> tags,
        String studio,
        AnimeRegion region,
        LocalDate releaseDate,
        Integer releaseYear,
        AnimeSeason releaseSeason,
        DayOfWeek broadcastWeekday,
        Integer totalEpisodes,
        Integer publishedEpisodeCount,
        BroadcastStatus broadcastStatus,
        OffsetDateTime createdAt) {

    public static AnimeDetailVO of(Anime anime, String coverUrl, String bannerUrl,
            AnimeCategoryBriefVO category, List<AnimeTagBriefVO> tags, int publishedEpisodeCount) {
        return builder()
                .id(String.valueOf(anime.getId()))
                .title(anime.getTitle())
                .originalTitle(anime.getOriginalTitle())
                .aliases(anime.getAliases() == null ? List.of() : anime.getAliases())
                .summary(anime.getSummary())
                .coverUrl(coverUrl)
                .bannerUrl(bannerUrl)
                .category(category)
                .tags(tags == null ? List.of() : tags)
                .studio(anime.getStudio())
                .region(anime.getRegion())
                .releaseDate(anime.getReleaseDate())
                .releaseYear(anime.getReleaseYear())
                .releaseSeason(anime.getReleaseSeason())
                .broadcastWeekday(anime.getBroadcastWeekday())
                .totalEpisodes(anime.getTotalEpisodes())
                .publishedEpisodeCount(publishedEpisodeCount)
                .broadcastStatus(anime.getBroadcastStatus())
                .createdAt(anime.getCreatedAt())
                .build();
    }
}
