package com.nep.yozora.search.anime.model.dto;

import java.time.OffsetDateTime;

import com.nep.yozora.search.anime.model.enums.ReindexTaskStatus;

import lombok.Builder;

/**
 * 持久化在 Redis 中的最近一次全量重建任务状态
 */
@Builder
public record ReindexTaskState(
        String taskId,
        ReindexTaskStatus status,
        String targetIndex,
        long indexedCount,
        long windowReplayedCount,
        OffsetDateTime startedAt,
        OffsetDateTime finishedAt,
        String errorMessage) {

    public static ReindexTaskState idle() {
        return ReindexTaskState.builder()
                .status(ReindexTaskStatus.IDLE)
                .indexedCount(0L)
                .windowReplayedCount(0L)
                .build();
    }
}
