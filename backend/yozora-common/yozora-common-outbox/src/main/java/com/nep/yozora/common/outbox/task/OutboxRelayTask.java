package com.nep.yozora.common.outbox.task;

import org.springframework.scheduling.annotation.Scheduled;

import com.nep.yozora.common.outbox.service.OutboxRelay;

import lombok.RequiredArgsConstructor;

/**
 * Outbox 定时中继与历史清理调度任务
 */
@RequiredArgsConstructor
public class OutboxRelayTask {

    private final OutboxRelay outboxRelay;

    /**
     * 定时捞取到期未投递的 Outbox 事件并中继至 RabbitMQ
     */
    @Scheduled(fixedDelayString = "${yozora.outbox.poll-interval:5s}")
    public void pollPendingEvents() {
        outboxRelay.relayPendingBatch();
    }

    /**
     * 定时物理清理已投递且超过保留期的历史 Outbox 事件
     */
    @Scheduled(fixedDelayString = "${yozora.outbox.cleanup-interval:1h}")
    public void cleanupSentEvents() {
        outboxRelay.cleanupSentEvents();
    }
}
