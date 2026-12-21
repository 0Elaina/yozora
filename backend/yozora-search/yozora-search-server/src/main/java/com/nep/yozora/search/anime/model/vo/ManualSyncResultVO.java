package com.nep.yozora.search.anime.model.vo;

/**
 * 管理端手动批量同步番剧索引结果视图
 */
public record ManualSyncResultVO(
        int requestedCount,
        int upsertedCount,
        int deletedCount) {
}
