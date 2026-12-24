package com.nep.yozora.interaction.common.mq;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.outbox.service.OutboxPublisher;
import com.nep.yozora.interaction.api.constants.InteractionEventConstants;
import com.nep.yozora.interaction.api.model.event.AnimeStatsChangedEvent;

import lombok.RequiredArgsConstructor;

/**
 * 互动领域事件发布器（按批拆分并在当前业务事务内写入通用 Outbox）
 */
@Component
@RequiredArgsConstructor
public class InteractionEventPublisher {

    private final OutboxPublisher outboxPublisher;

    /**
     * 在当前事务内写入单个番剧互动统计变更瘦事件
     *
     * @param animeId 番剧 ID
     */
    public void publishAnimeStatsChanged(Long animeId) {
        if (animeId != null) {
            publishAnimeStatsChanged(List.of(animeId));
        }
    }

    /**
     * 在当前事务内批量写入番剧互动统计变更瘦事件（去重并按每批 100 条切分）
     *
     * @param animeIds 受影响的番剧 ID 集合
     */
    public void publishAnimeStatsChanged(Collection<Long> animeIds) {
        if (animeIds == null || animeIds.isEmpty()) {
            return;
        }
        List<Long> distinctIds = animeIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (distinctIds.isEmpty()) {
            return;
        }

        OffsetDateTime occurredAt = TimeUtils.utcNow();
        for (int start = 0; start < distinctIds.size(); start += 100) {
            int end = Math.min(start + 100, distinctIds.size());
            List<Long> batch = List.copyOf(distinctIds.subList(start, end));
            outboxPublisher.publish(
                    InteractionEventConstants.EXCHANGE,
                    InteractionEventConstants.ROUTING_KEY_ANIME_STATS_CHANGED,
                    InteractionEventConstants.EVENT_TYPE_ANIME_STATS_CHANGED,
                    new AnimeStatsChangedEvent(batch, occurredAt));
        }
    }
}
