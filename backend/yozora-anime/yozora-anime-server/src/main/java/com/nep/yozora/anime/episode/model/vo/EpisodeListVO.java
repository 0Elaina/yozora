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
        Integer sortOrder) {

    public static EpisodeListVO of(Episode episode, Integer durationSeconds) {
        return builder()
                .id(String.valueOf(episode.getId()))
                .episodeType(episode.getEpisodeType())
                .episodeNumber(episode.getEpisodeNumber())
                .title(episode.getTitle())
                .airDate(episode.getAirDate())
                .durationSeconds(durationSeconds)
                .sortOrder(episode.getSortOrder())
                .build();
    }
}
