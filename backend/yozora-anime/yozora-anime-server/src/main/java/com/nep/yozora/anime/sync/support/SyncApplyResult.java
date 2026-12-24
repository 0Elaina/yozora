package com.nep.yozora.anime.sync.support;

/**
 * 增量同步事务内写库产物，供事务提交后的缓存清理与结果汇总使用
 */
public record SyncApplyResult(
        String title,
        boolean metadataChanged,
        boolean published,
        boolean coverApplied,
        SyncEpisodeApplier.EpisodeSyncOutcome episodeOutcome) {
}
