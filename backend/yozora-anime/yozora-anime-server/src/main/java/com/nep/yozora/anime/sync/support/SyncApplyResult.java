package com.nep.yozora.anime.sync.support;

/**
 * 增量同步事务内写库产物，供事务提交后的缓存清理、事件发布与旧封面回收使用
 */
public record SyncApplyResult(
        String title,
        boolean metadataChanged,
        boolean published,
        boolean coverApplied,
        Long obsoleteCoverFileId,
        SyncEpisodeApplier.EpisodeSyncOutcome episodeOutcome) {
}
