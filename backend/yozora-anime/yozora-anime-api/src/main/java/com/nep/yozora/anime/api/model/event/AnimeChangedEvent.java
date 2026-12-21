package com.nep.yozora.anime.api.model.event;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 番剧公开元数据变更瘦事件（携带变更番剧 ID 集合，消费端按 ID 反查权威快照）
 *
 * @param animeIds   受影响的番剧 ID 列表
 * @param occurredAt 事件产生时间 (UTC)
 */
public record AnimeChangedEvent(
        List<Long> animeIds,
        OffsetDateTime occurredAt) {
}
