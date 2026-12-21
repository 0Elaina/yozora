package com.nep.yozora.search.common.event;

import java.time.OffsetDateTime;

/**
 * 番剧 ES 全量重建完成服务内事件（用于解耦通知排行榜等子域刷新缓存）
 */
public record AnimeIndexRebuiltEvent(
        String taskId,
        String targetIndex,
        long indexedCount,
        OffsetDateTime occurredAt) {
}
