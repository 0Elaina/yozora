package com.nep.yozora.anime.common.mq;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.nep.yozora.anime.api.constants.AnimeEventConstants;
import com.nep.yozora.anime.api.model.event.AnimeChangedEvent;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mq.utils.MqEventUtils;

import lombok.RequiredArgsConstructor;

/**
 * 番剧领域事件发布器（按批拆分并在事务提交后静默广播变更瘦事件）
 */
@Component
@RequiredArgsConstructor
public class AnimeEventPublisher {

    private static final int MAX_BATCH_SIZE = 100;

    private final RabbitTemplate rabbitTemplate;

    /**
     * 发布番剧公开元数据变更瘦事件（支持任意数量 ID 自动去重与分批）
     *
     * @param animeIds 受影响的番剧 ID 集合
     */
    public void publishAnimeChangedQuietly(Collection<Long> animeIds) {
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
                        AnimeEventConstants.EXCHANGE,
                        AnimeEventConstants.ROUTING_KEY_ANIME_CHANGED,
                        AnimeEventConstants.EVENT_TYPE_ANIME_CHANGED,
                        new AnimeChangedEvent(batch, occurredAt));
            }
        });
    }
}
