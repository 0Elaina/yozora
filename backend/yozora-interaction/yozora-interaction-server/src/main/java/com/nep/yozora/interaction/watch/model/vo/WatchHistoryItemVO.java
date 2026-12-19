package com.nep.yozora.interaction.watch.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.interaction.watch.model.entity.WatchHistory;

import lombok.Builder;

/**
 * C 端观看历史单条卡片视图
 */
@Builder
public record WatchHistoryItemVO(
        String animeId,
        String title,
        String originalTitle,
        String coverUrl,
        Integer totalEpisodes,
        int publishedEpisodeCount,
        BroadcastStatus broadcastStatus,
        boolean animeAvailable,
        String episodeId,
        EpisodeType episodeType,
        String episodeNumber,
        String episodeTitle,
        boolean episodeAvailable,
        int progressSeconds,
        int durationSeconds,
        boolean completed,
        OffsetDateTime watchedAt) {

    public static WatchHistoryItemVO of(
            WatchHistory history,
            AnimeInternalSummaryDTO anime,
            EpisodeInternalSummaryDTO episode) {
        WatchHistoryItemVOBuilder builder = builder()
                .animeId(String.valueOf(history.getAnimeId()))
                .episodeId(String.valueOf(history.getEpisodeId()))
                .progressSeconds(history.getProgressSeconds())
                .durationSeconds(history.getDurationSeconds())
                .completed(Boolean.TRUE.equals(history.getCompleted()))
                .watchedAt(history.getWatchedAt());

        if (anime != null) {
            builder.title(anime.title())
                    .originalTitle(anime.originalTitle())
                    .coverUrl(anime.coverUrl())
                    .totalEpisodes(anime.totalEpisodes())
                    .publishedEpisodeCount(anime.publishedEpisodeCount())
                    .broadcastStatus(anime.broadcastStatus())
                    .animeAvailable(anime.available());
        }

        if (episode != null) {
            builder.episodeType(episode.episodeType())
                    .episodeNumber(episode.episodeNumber())
                    .episodeTitle(episode.title())
                    .episodeAvailable(episode.available());
        }

        return builder.build();
    }
}
