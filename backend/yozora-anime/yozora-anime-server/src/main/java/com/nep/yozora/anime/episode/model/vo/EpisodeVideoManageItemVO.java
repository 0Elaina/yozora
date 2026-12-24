package com.nep.yozora.anime.episode.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;

import lombok.Builder;

/**
 * 管理端全局分集视频转码列表项视图
 */
@Builder
public record EpisodeVideoManageItemVO(
        String id,
        String animeId,
        String animeTitle,
        String episodeId,
        EpisodeType episodeType,
        String episodeNumber,
        String episodeTitle,
        String sourceFileId,
        Integer attemptCount,
        EpisodeVideoStatus status,
        boolean active,
        Integer durationSeconds,
        String errorMessage,
        OffsetDateTime finishedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static EpisodeVideoManageItemVO of(
            EpisodeVideo video,
            Episode episode,
            String animeTitle) {
        boolean active = episode != null && video.getId().equals(episode.getActiveVideoId());
        return builder()
                .id(String.valueOf(video.getId()))
                .animeId(episode != null && episode.getAnimeId() != null ? String.valueOf(episode.getAnimeId()) : null)
                .animeTitle(animeTitle)
                .episodeId(String.valueOf(video.getEpisodeId()))
                .episodeType(episode != null ? episode.getEpisodeType() : null)
                .episodeNumber(episode != null ? episode.getEpisodeNumber() : null)
                .episodeTitle(episode != null ? episode.getTitle() : null)
                .sourceFileId(String.valueOf(video.getSourceFileId()))
                .attemptCount(video.getAttemptCount())
                .status(video.getStatus())
                .active(active)
                .durationSeconds(video.getDurationSeconds())
                .errorMessage(video.getErrorMessage())
                .finishedAt(video.getFinishedAt())
                .createdAt(video.getCreatedAt())
                .updatedAt(video.getUpdatedAt())
                .build();
    }
}
