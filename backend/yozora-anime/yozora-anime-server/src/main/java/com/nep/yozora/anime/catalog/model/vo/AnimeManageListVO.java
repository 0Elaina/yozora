package com.nep.yozora.anime.catalog.model.vo;

import java.time.OffsetDateTime;
import java.util.List;

import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.AnimeRegion;
import com.nep.yozora.anime.catalog.model.enums.AnimeSeason;
import com.nep.yozora.anime.catalog.model.enums.BroadcastStatus;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;

import lombok.Builder;

/**
 * 番剧后台分页列表视图
 */
@Builder
public record AnimeManageListVO(
        String id,
        String title,
        String originalTitle,
        String coverUrl,
        AnimeCategoryBriefVO category,
        List<AnimeTagBriefVO> tags,
        AnimeRegion region,
        Integer releaseYear,
        AnimeSeason releaseSeason,
        Integer totalEpisodes,
        BroadcastStatus broadcastStatus,
        PublishStatus publishStatus,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static AnimeManageListVO of(Anime anime, String coverUrl, AnimeCategoryBriefVO category,
            List<AnimeTagBriefVO> tags) {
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
                .totalEpisodes(anime.getTotalEpisodes())
                .broadcastStatus(anime.getBroadcastStatus())
                .publishStatus(anime.getPublishStatus())
                .createdAt(anime.getCreatedAt())
                .updatedAt(anime.getUpdatedAt())
                .build();
    }
}
