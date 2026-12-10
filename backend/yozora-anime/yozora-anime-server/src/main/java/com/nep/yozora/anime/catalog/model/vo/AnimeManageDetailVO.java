package com.nep.yozora.anime.catalog.model.vo;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.AnimeRegion;
import com.nep.yozora.anime.catalog.model.enums.AnimeSeason;
import com.nep.yozora.anime.catalog.model.enums.BroadcastStatus;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;

import lombok.Builder;

/**
 * 番剧后台编辑回显详情视图
 */
@Builder
public record AnimeManageDetailVO(
        String id,
        String title,
        String originalTitle,
        List<String> aliases,
        String summary,
        AnimeCategoryBriefVO category,
        List<AnimeTagBriefVO> tags,
        String coverFileId,
        String coverUrl,
        String bannerFileId,
        String bannerUrl,
        String studio,
        AnimeRegion region,
        LocalDate releaseDate,
        Integer releaseYear,
        AnimeSeason releaseSeason,
        DayOfWeek broadcastWeekday,
        Integer totalEpisodes,
        BroadcastStatus broadcastStatus,
        PublishStatus publishStatus,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static AnimeManageDetailVO of(Anime anime, String coverUrl, String bannerUrl,
            AnimeCategoryBriefVO category, List<AnimeTagBriefVO> tags) {
        return builder()
                .id(String.valueOf(anime.getId()))
                .title(anime.getTitle())
                .originalTitle(anime.getOriginalTitle())
                .aliases(anime.getAliases() == null ? List.of() : anime.getAliases())
                .summary(anime.getSummary())
                .category(category)
                .tags(tags == null ? List.of() : tags)
                .coverFileId(anime.getCoverFileId() == null ? null : String.valueOf(anime.getCoverFileId()))
                .coverUrl(coverUrl)
                .bannerFileId(anime.getBannerFileId() == null ? null : String.valueOf(anime.getBannerFileId()))
                .bannerUrl(bannerUrl)
                .studio(anime.getStudio())
                .region(anime.getRegion())
                .releaseDate(anime.getReleaseDate())
                .releaseYear(anime.getReleaseYear())
                .releaseSeason(anime.getReleaseSeason())
                .broadcastWeekday(anime.getBroadcastWeekday())
                .totalEpisodes(anime.getTotalEpisodes())
                .broadcastStatus(anime.getBroadcastStatus())
                .publishStatus(anime.getPublishStatus())
                .createdAt(anime.getCreatedAt())
                .updatedAt(anime.getUpdatedAt())
                .build();
    }
}
