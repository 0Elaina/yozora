package com.nep.yozora.anime.sync.model.dto;

import java.util.List;

import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.SyncMode;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 批量增量同步已关联番剧请求（异步任务执行）
 */
public record BatchSyncAnimeRequest(
        ExternalSource source,
        @NotEmpty(message = "番剧 ID 列表不能为空") @Size(max = AnimeSyncProperties.HARD_MAX_BATCH_SIZE, message = "单次批量同步最多支持 20 部番剧") List<@NotNull(message = "番剧 ID 不能为空") @Positive(message = "番剧 ID 必须大于 0") Long> animeIds,
        SyncMode syncMode,
        Boolean syncEpisodes,
        Boolean replaceCover) {

    public ExternalSource resolvedSource() {
        return source != null ? source : ExternalSource.BANGUMI;
    }

    public SyncMode resolvedSyncMode() {
        return syncMode != null ? syncMode : SyncMode.FILL_MISSING;
    }

    public boolean resolvedSyncEpisodes() {
        return syncEpisodes == null || syncEpisodes;
    }

    public boolean resolvedReplaceCover() {
        return Boolean.TRUE.equals(replaceCover);
    }
}
