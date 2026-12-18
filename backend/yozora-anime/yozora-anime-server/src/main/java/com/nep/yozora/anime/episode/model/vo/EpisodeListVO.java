package com.nep.yozora.anime.episode.model.vo;

import java.time.LocalDate;

import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.enums.EpisodeType;

import lombok.Builder;

/**
 * C 端分集列表条目视图
 */
@Builder
public record EpisodeListVO(
        String id,
        EpisodeType episodeType,
        String episodeNumber,
        String title,
        LocalDate airDate,
        Integer durationSeconds,
        boolean playable,
        Integer sortOrder) {

    public static EpisodeListVO of(Episode episode, Integer durationSeconds, boolean playable) {
        return builder()
                .id(String.valueOf(episode.getId()))
                .episodeType(episode.getEpisodeType())
                .episodeNumber(episode.getEpisodeNumber())
                .title(episode.getTitle())
                .airDate(episode.getAirDate())
                .durationSeconds(durationSeconds)
                .playable(playable)
                .sortOrder(episode.getSortOrder())
                .build();
    }
}
