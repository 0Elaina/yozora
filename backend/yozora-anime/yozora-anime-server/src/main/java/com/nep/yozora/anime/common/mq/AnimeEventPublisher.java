package com.nep.yozora.anime.common.mq;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.nep.yozora.anime.api.constants.AnimeEventConstants;
import com.nep.yozora.anime.api.model.event.AnimeChangedEvent;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.outbox.service.OutboxPublisher;

import lombok.RequiredArgsConstructor;

/**
 * 番剧领域事件发布器（按批拆分并在当前业务事务内写入通用 Outbox）
 */
@Component
@RequiredArgsConstructor
public class AnimeEventPublisher {

    private final OutboxPublisher outboxPublisher;

    /**
     * 在当前事务内写入番剧公开元数据变更瘦事件（自动去重并按每批 100 条拆分）
     *
     * @param animeIds 受影响的番剧 ID 集合
     */
    public void publishAnimeChanged(Collection<Long> animeIds) {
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
                    AnimeEventConstants.EXCHANGE,
                    AnimeEventConstants.ROUTING_KEY_ANIME_CHANGED,
                    AnimeEventConstants.EVENT_TYPE_ANIME_CHANGED,
                    new AnimeChangedEvent(batch, occurredAt));
        }
    }
}
