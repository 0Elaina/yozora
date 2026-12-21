package com.nep.yozora.interaction.api.model.event;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 番剧互动统计变更瘦事件（携带变更番剧 ID 集合，消费端按 ID 反查最新权威统计）
 *
 * @param animeIds   受影响的番剧 ID 列表
 * @param occurredAt 事件产生时间 (UTC)
 */
public record AnimeStatsChangedEvent(
        List<Long> animeIds,
        OffsetDateTime occurredAt) {
}
