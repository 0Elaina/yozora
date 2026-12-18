package com.nep.yozora.anime.episode.model.vo;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeType;

import lombok.Builder;

/**
 * 管理端分集编辑回显详情视图
 */
@Builder
public record EpisodeManageDetailVO(
        String id,
        String animeId,
        EpisodeType episodeType,
        String episodeNumber,
        String title,
        String originalTitle,
        String summary,
        LocalDate airDate,
        Integer durationSeconds,
        String activeVideoId,
        boolean hasProcessingVideo,
        Integer sortOrder,
        EpisodePublishStatus publishStatus,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static EpisodeManageDetailVO of(Episode episode, Integer durationSeconds, boolean hasProcessingVideo) {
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
                .activeVideoId(episode.getActiveVideoId() == null ? null : String.valueOf(episode.getActiveVideoId()))
                .hasProcessingVideo(hasProcessingVideo)
                .sortOrder(episode.getSortOrder())
                .publishStatus(episode.getPublishStatus())
                .createdAt(episode.getCreatedAt())
                .updatedAt(episode.getUpdatedAt())
                .build();
    }
}
