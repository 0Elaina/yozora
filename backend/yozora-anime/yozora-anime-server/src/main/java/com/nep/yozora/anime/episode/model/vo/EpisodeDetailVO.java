package com.nep.yozora.anime.episode.model.vo;

import java.time.LocalDate;

import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.enums.EpisodeType;

import lombok.Builder;

/**
 * C 端单集播放页详情视图
 */
@Builder
public record EpisodeDetailVO(
        String id,
        String animeId,
        EpisodeType episodeType,
        String episodeNumber,
        String title,
        String originalTitle,
        String summary,
        LocalDate airDate,
        Integer durationSeconds,
        boolean playable,
        Integer sortOrder) {

    public static EpisodeDetailVO of(Episode episode, Integer durationSeconds, boolean playable) {
        return builder()
                .id(String.valueOf(episode.getId()))
                .animeId(String.valueOf(episode.getAnimeId()))
                .episodeType(episode.getEpisodeType())
                .episodeNumber(episode.getEpisodeNumber())
                .title(episode.getTitle())
                .originalTitle(episode.getOriginalTitle())
                .summary(episode.getSummary())
                .airDate(episode.getAirDate())
                .durationSeconds(durationSeconds)
                .playable(playable)
                .sortOrder(episode.getSortOrder())
                .build();
    }
}
