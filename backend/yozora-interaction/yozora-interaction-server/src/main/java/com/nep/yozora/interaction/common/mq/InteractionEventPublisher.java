package com.nep.yozora.interaction.common.mq;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mq.utils.MqEventUtils;
import com.nep.yozora.interaction.api.constants.InteractionEventConstants;
import com.nep.yozora.interaction.api.model.event.AnimeStatsChangedEvent;

import lombok.RequiredArgsConstructor;

/**
 * 互动领域事件发布器（按批拆分并在事务提交后静默广播统计变更瘦事件）
 */
@Component
@RequiredArgsConstructor
public class InteractionEventPublisher {

    private static final int MAX_BATCH_SIZE = 100;

    private final RabbitTemplate rabbitTemplate;

    /**
     * 发布单个番剧互动统计变更瘦事件
     *
     * @param animeId 番剧 ID
     */
    public void publishAnimeStatsChangedQuietly(Long animeId) {
        if (animeId != null) {
            publishAnimeStatsChangedQuietly(List.of(animeId));
        }
    }

    /**
     * 批量发布番剧互动统计变更瘦事件（去重并按批切分）
     *
     * @param animeIds 受影响的番剧 ID 集合
     */
    public void publishAnimeStatsChangedQuietly(Collection<Long> animeIds) {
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

        MqEventUtils.runAfterCommit(() -> {
            OffsetDateTime occurredAt = TimeUtils.utcNow();
            for (int start = 0; start < distinctIds.size(); start += MAX_BATCH_SIZE) {
                int end = Math.min(start + MAX_BATCH_SIZE, distinctIds.size());
                List<Long> batch = List.copyOf(distinctIds.subList(start, end));
                MqEventUtils.publishQuietly(
                        rabbitTemplate,
                        InteractionEventConstants.EXCHANGE,
                        InteractionEventConstants.ROUTING_KEY_ANIME_STATS_CHANGED,
                        InteractionEventConstants.EVENT_TYPE_ANIME_STATS_CHANGED,
                        new AnimeStatsChangedEvent(batch, occurredAt));
            }
        });
    }
}
