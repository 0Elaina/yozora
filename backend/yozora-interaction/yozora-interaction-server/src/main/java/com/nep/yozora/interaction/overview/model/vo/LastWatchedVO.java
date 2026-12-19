package com.nep.yozora.interaction.overview.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.interaction.watch.model.entity.WatchHistory;

import lombok.Builder;

/**
 * 番剧详情页上次观看轻量快照视图
 */
@Builder
public record LastWatchedVO(
        String episodeId,
        int progressSeconds,
        int durationSeconds,
        boolean completed,
        OffsetDateTime watchedAt) {

    public static LastWatchedVO of(WatchHistory history) {
        return builder()
                .episodeId(String.valueOf(history.getEpisodeId()))
                .progressSeconds(history.getProgressSeconds())
                .durationSeconds(history.getDurationSeconds())
                .completed(Boolean.TRUE.equals(history.getCompleted()))
                .watchedAt(history.getWatchedAt())
                .build();
    }
}
