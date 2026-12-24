package com.nep.yozora.common.outbox.service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.TraceHeaders;
import com.nep.yozora.common.core.utils.StrUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.outbox.model.OutboxEvent;
import com.nep.yozora.common.outbox.properties.OutboxProperties;
import com.nep.yozora.common.outbox.repository.OutboxEventRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 通用 Outbox 中继执行器
 * 负责短事务租约抢占、事务外 RabbitMQ 发送与 Broker Confirm 校验、指数退避重试及历史记录清理
 */
@Slf4j
@RequiredArgsConstructor
public class OutboxRelay {

    private final OutboxEventRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final TransactionTemplate transactionTemplate;
    private final Executor fastDispatchExecutor;
    private final OutboxProperties properties;

    /**
     * 提交单条事件的异步快发任务（队列满时静默丢弃，交由定时轮询兜底）
     *
     * @param eventId Outbox 事件主键 ID
     */
    public void dispatchAsync(Long eventId) {
        if (eventId == null) {
            return;
        }
        fastDispatchExecutor.execute(() -> dispatchById(eventId));
    }

    /**
     * 即时抢占并投递单条事件
     *
     * @param eventId Outbox 事件主键 ID
     * @return 是否成功投递并获 Broker 确认
     */
    public boolean dispatchById(Long eventId) {
        if (eventId == null) {
            return false;
        }
        OffsetDateTime now = TimeUtils.utcNow();
        OffsetDateTime leaseUntil = now.plus(properties.leaseDuration());

        Optional<OutboxEvent> claimed = transactionTemplate.execute(
                status -> repository.claimById(eventId, now, leaseUntil));
        if (claimed == null || claimed.isEmpty()) {
            return false;
        }
        return deliverClaimedEvent(claimed.get());
    }

    /**
     * 批量抢占并投递到期未发送事件
     *
     * @return 本轮成功投递确认的事件条数
     */
    public int relayPendingBatch() {
        OffsetDateTime now = TimeUtils.utcNow();
        OffsetDateTime leaseUntil = now.plus(properties.leaseDuration());

        List<OutboxEvent> claimed = transactionTemplate.execute(
                status -> repository.claimDueBatch(now, leaseUntil, properties.batchSize()));
        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }

        int sentCount = 0;
        for (OutboxEvent event : claimed) {
            if (deliverClaimedEvent(event)) {
                sentCount++;
            }
        }
        if (sentCount > 0 || claimed.size() > sentCount) {
            log.info("Outbox 批量中继完成: claimed={}, sent={}, failed={}",
                    claimed.size(), sentCount, claimed.size() - sentCount);
        }
        return sentCount;
    }

    /**
     * 清理超过保留期的已投递历史事件
     *
     * @return 本轮物理删除的记录条数
     */
    public int cleanupSentEvents() {
        OffsetDateTime cutoff = TimeUtils.utcNow().minus(properties.retentionPeriod());
        int deleted = repository.deleteSentBefore(cutoff, properties.batchSize());
        if (deleted > 0) {
            log.info("Outbox 已清理过期历史事件: deleted={}, cutoff={}", deleted, cutoff);
        }
        return deleted;
    }

    private boolean deliverClaimedEvent(OutboxEvent event) {
        try {
            sendAndAwaitConfirm(event);
            repository.markSent(event.id(), TimeUtils.utcNow());
            return true;
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            handleDeliveryFailure(event, ex);
            return false;
        }
    }

    private void sendAndAwaitConfirm(OutboxEvent event) throws Exception {
        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setContentEncoding(StandardCharsets.UTF_8.name());
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        props.setMessageId(String.valueOf(event.id()));
        props.setType(event.eventType());
        props.setTimestamp(Date.from(event.createdAt().toInstant()));
        if (StringUtils.hasText(event.requestId())) {
            props.setHeader(TraceHeaders.REQUEST_ID, event.requestId());
        }

        Message message = new Message(event.payloadJson().getBytes(StandardCharsets.UTF_8), props);
        CorrelationData correlationData = new CorrelationData(String.valueOf(event.id()));

        rabbitTemplate.send(event.exchange(), event.routingKey(), message, correlationData);

        CorrelationData.Confirm confirm = correlationData.getFuture()
                .get(properties.confirmTimeout().toMillis(), TimeUnit.MILLISECONDS);
        if (confirm == null || !confirm.ack()) {
            String reason = confirm != null ? confirm.reason() : "confirm is null";
            throw new IllegalStateException("RabbitMQ Broker 拒绝确认消息: " + reason);
        }
        if (correlationData.getReturned() != null) {
            var returned = correlationData.getReturned();
            throw new IllegalStateException("RabbitMQ 消息无法路由被退回: replyCode=" + returned.getReplyCode()
                    + ", replyText=" + returned.getReplyText());
        }
    }

    private void handleDeliveryFailure(OutboxEvent event, Exception ex) {
        int nextRetryCount = event.retryCount() + 1;
        String rawError = StringUtils.hasText(ex.getMessage()) ? ex.getMessage().strip() : ex.getClass().getSimpleName();
        String limitedError = StrUtils.limit(rawError, properties.maxErrorLength());

        if (nextRetryCount >= properties.maxRetries()) {
            repository.markDead(event.id(), nextRetryCount, limitedError);
            log.error("Outbox 事件投递超过最大重试上限，已转入 DEAD: eventId={}, exchange={}, routingKey={}, eventType={}, retryCount={}",
                    event.id(), event.exchange(), event.routingKey(), event.eventType(), nextRetryCount, ex);
            return;
        }

        Duration delay = resolveBackoffDelay(nextRetryCount);
        OffsetDateTime nextRetryAt = TimeUtils.utcNow().plus(delay);
        repository.markRetry(event.id(), nextRetryCount, nextRetryAt, limitedError);
        log.warn("Outbox 事件投递失败，等待退避重试: eventId={}, exchange={}, routingKey={}, retryCount={}, nextRetryAt={}",
                event.id(), event.exchange(), event.routingKey(), nextRetryCount, nextRetryAt, ex);
    }

    private Duration resolveBackoffDelay(int retryCount) {
        int shift = Math.min(Math.max(retryCount - 1, 0), 20);
        long baseMillis = properties.baseRetryDelay().toMillis();
        long maxMillis = properties.maxRetryDelay().toMillis();
        long multiplier = 1L << shift;
        long computed = baseMillis > maxMillis / multiplier ? maxMillis : baseMillis * multiplier;
        return Duration.ofMillis(Math.min(computed, maxMillis));
    }
}
