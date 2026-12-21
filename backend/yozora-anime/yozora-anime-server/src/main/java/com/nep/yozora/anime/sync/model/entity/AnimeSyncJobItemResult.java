package com.nep.yozora.anime.sync.model.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.nep.yozora.anime.sync.model.enums.SyncItemStatus;

import lombok.Builder;

/**
 * 同步任务单条执行结果明细（序列化存入 anime_sync_jobs.results JSONB 列）
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record AnimeSyncJobItemResult(
        String externalId,
        String animeId,
        String title,
        SyncItemStatus status,
        Integer episodesAdded,
        Integer episodesUpdated,
        Boolean coverImported,
        String warning,
        String errorMessage) {
}
