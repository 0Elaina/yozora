package com.nep.yozora.interaction.favorite.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.interaction.favorite.model.entity.UserFavorite;

import lombok.Builder;

/**
 * C 端我的收藏单条番剧卡片视图
 */
@Builder
public record FavoriteItemVO(
        String animeId,
        String title,
        String originalTitle,
        String coverUrl,
        Integer releaseYear,
        AnimeSeason releaseSeason,
        Integer totalEpisodes,
        int publishedEpisodeCount,
        BroadcastStatus broadcastStatus,
        boolean available,
        OffsetDateTime favoritedAt) {

    public static FavoriteItemVO of(UserFavorite favorite, AnimeInternalSummaryDTO summary) {
        if (summary == null) {
            return builder()
                    .animeId(String.valueOf(favorite.getAnimeId()))
                    .publishedEpisodeCount(0)
                    .available(false)
                    .favoritedAt(favorite.getCreatedAt())
                    .build();
        }
        return builder()
                .animeId(String.valueOf(favorite.getAnimeId()))
                .title(summary.title())
                .originalTitle(summary.originalTitle())
                .coverUrl(summary.coverUrl())
                .releaseYear(summary.releaseYear())
                .releaseSeason(summary.releaseSeason())
                .totalEpisodes(summary.totalEpisodes())
                .publishedEpisodeCount(summary.publishedEpisodeCount())
                .broadcastStatus(summary.broadcastStatus())
                .available(summary.available())
                .favoritedAt(favorite.getCreatedAt())
                .build();
    }
}
