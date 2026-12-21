package com.nep.yozora.anime.sync.model.dto;

import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.SyncMode;

/**
 * 单部番剧手动同步刷新请求
 */
public record SyncAnimeRequest(
        ExternalSource source,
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
