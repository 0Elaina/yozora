package com.nep.yozora.anime.episode.model.vo;

import java.time.OffsetDateTime;
import java.util.List;

import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;

import lombok.Builder;

/**
 * 管理端分集视频版本视图
 */
@Builder
public record EpisodeVideoVO(
        String id,
        String episodeId,
        String sourceFileId,
        Integer attemptCount,
        EpisodeVideoStatus status,
        boolean active,
        Integer durationSeconds,
        Integer sourceWidth,
        Integer sourceHeight,
        String masterPlaylistUrl,
        List<EpisodeVideoVariantVO> variants,
        String errorMessage,
        OffsetDateTime finishedAt,
        OffsetDateTime replacedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public EpisodeVideoVO {
        variants = variants == null ? List.of() : List.copyOf(variants);
    }

    public static EpisodeVideoVO of(
            EpisodeVideo video,
            boolean active,
            String masterPlaylistUrl,
            List<EpisodeVideoVariantVO> variants) {
        return builder()
                .id(String.valueOf(video.getId()))
                .episodeId(String.valueOf(video.getEpisodeId()))
                .sourceFileId(String.valueOf(video.getSourceFileId()))
                .attemptCount(video.getAttemptCount())
                .status(video.getStatus())
                .active(active)
                .durationSeconds(video.getDurationSeconds())
                .sourceWidth(video.getSourceWidth())
                .sourceHeight(video.getSourceHeight())
                .masterPlaylistUrl(masterPlaylistUrl)
                .variants(variants)
                .errorMessage(video.getErrorMessage())
                .finishedAt(video.getFinishedAt())
                .replacedAt(video.getReplacedAt())
                .createdAt(video.getCreatedAt())
                .updatedAt(video.getUpdatedAt())
                .build();
    }
}
