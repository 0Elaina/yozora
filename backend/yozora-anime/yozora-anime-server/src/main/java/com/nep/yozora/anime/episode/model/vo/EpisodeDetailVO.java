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
        Integer sortOrder) {

    public static EpisodeDetailVO of(Episode episode, Integer durationSeconds) {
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
                .sortOrder(episode.getSortOrder())
                .build();
    }
}
