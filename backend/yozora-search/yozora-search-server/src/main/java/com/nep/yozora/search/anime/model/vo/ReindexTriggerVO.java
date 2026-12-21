package com.nep.yozora.search.anime.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.search.anime.model.enums.ReindexTaskStatus;

/**
 * 触发全量重建索引响应视图
 */
public record ReindexTriggerVO(
        String taskId,
        ReindexTaskStatus status,
        OffsetDateTime startedAt) {
}
