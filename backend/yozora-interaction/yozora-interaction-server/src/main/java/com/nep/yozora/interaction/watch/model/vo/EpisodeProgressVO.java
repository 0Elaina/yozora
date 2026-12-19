package com.nep.yozora.interaction.watch.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.interaction.watch.model.entity.EpisodeProgress;

import lombok.Builder;

/**
 * 单集播放进度视图
 */
@Builder
public record EpisodeProgressVO(
        String episodeId,
        String animeId,
        int progressSeconds,
        int durationSeconds,
        boolean completed,
        OffsetDateTime watchedAt) {

    public static EpisodeProgressVO of(EpisodeProgress progress) {
        return builder()
                .episodeId(String.valueOf(progress.getEpisodeId()))
                .animeId(String.valueOf(progress.getAnimeId()))
                .progressSeconds(progress.getProgressSeconds())
                .durationSeconds(progress.getDurationSeconds())
                .completed(Boolean.TRUE.equals(progress.getCompleted()))
                .watchedAt(progress.getWatchedAt())
                .build();
    }
}
