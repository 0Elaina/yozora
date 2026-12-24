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
 * 负责短事务租约抢占、事务外 RabbitMQ 发送与 Broker Confirm 校验、租约 CAS 回写、封顶指数退避自愈及历史清理
 */
@Slf4j
@RequiredArgsConstructor
public class OutboxRelay {

    private final OutboxEventRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final TransactionTemplate transactionTemplate;
    private final Executor fastDispatchExecutor;
    private final OutboxProperties properties;

    public void dispatchAsync(Long eventId) {
        if (eventId == null) {
            return;
        }
        fastDispatchExecutor.execute(() -> dispatchById(eventId));
    }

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

    public int relayPendingBatch() {
        OffsetDateTime now = TimeUtils.utcNow();
        OffsetDateTime leaseUntil = now.plus(properties.leaseDuration());

        List<OutboxEvent> claimed = transactionTemplate.execute(
                status -> repository.claimDueBatch(now, leaseUntil, properties.batchSize()));
        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }

        int sentCount = 0;
        int failedCount = 0;
        int consecutiveFailures = 0;
        Duration leaseSafetyMargin = properties.confirmTimeout();

        for (OutboxEvent event : claimed) {
            // 租约余量不足一次 Broker 确认超时时停止继续发送，避免租约过期与并发中继冲突
            if (!TimeUtils.utcNow().plus(leaseSafetyMargin).isBefore(event.nextRetryAt())) {
                log.warn("Outbox 本批剩余租约时间不足，提前结束本轮中继等待下轮续投: sent={}, remaining={}",
                        sentCount, claimed.size() - sentCount - failedCount);
                break;
            }
            if (deliverClaimedEvent(event)) {
                sentCount++;
                consecutiveFailures = 0;
            } else {
                failedCount++;
                consecutiveFailures++;
                if (consecutiveFailures >= properties.maxConsecutiveFailures()) {
                    log.warn("Outbox 连续投递失败达到熔断阈值，提前结束本轮中继: consecutiveFailures={}, sent={}",
                            consecutiveFailures, sentCount);
                    break;
                }
            }
        }
        if (sentCount > 0 || failedCount > 0) {
            log.info("Outbox 批量中继完成: claimed={}, sent={}, failed={}",
                    claimed.size(), sentCount, failedCount);
        }
        return sentCount;
    }

    public int cleanupSentEvents() {
        OffsetDateTime cutoff = TimeUtils.utcNow().minus(properties.retentionPeriod());
        int deleted = repository.deleteSentBefore(cutoff, properties.batchSize());
        if (deleted > 0) {
            log.info("Outbox 已清理过期历史事件: deleted={}, cutoff={}", deleted, cutoff);
        }
        return deleted;
    }

    private boolean deliverClaimedEvent(OutboxEvent event) {
        OffsetDateTime expectedLeaseUntil = event.nextRetryAt();
        try {
            sendAndAwaitConfirm(event);
            int updated = repository.markSent(event.id(), expectedLeaseUntil, TimeUtils.utcNow());
            if (updated == 0) {
                log.warn("Outbox 事件标记 SENT 时租约已变更（可能已被其他线程接管）: eventId={}", event.id());
            }
            return true;
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            handleDeliveryFailure(event, expectedLeaseUntil, ex);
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

    private void handleDeliveryFailure(OutboxEvent event, OffsetDateTime expectedLeaseUntil, Exception ex) {
        int nextRetryCount = event.retryCount() + 1;
        String rawError = StringUtils.hasText(ex.getMessage()) ? ex.getMessage().strip() : ex.getClass().getSimpleName();
        String limitedError = StrUtils.limit(rawError, properties.maxErrorLength());

        Duration delay = resolveBackoffDelay(nextRetryCount);
        OffsetDateTime nextRetryAt = TimeUtils.utcNow().plus(delay);
        int updated = repository.markRetry(event.id(), expectedLeaseUntil, nextRetryCount, nextRetryAt, limitedError);
        if (updated == 0) {
            log.warn("Outbox 事件回写重试状态时租约已变更，跳过覆盖: eventId={}", event.id());
            return;
        }

        if (nextRetryCount >= properties.alertRetryThreshold()) {
            log.error("Outbox 事件持续投递失败（保持封顶退避自愈重试）: eventId={}, exchange={}, routingKey={}, eventType={}, retryCount={}, nextRetryAt={}",
                    event.id(), event.exchange(), event.routingKey(), event.eventType(), nextRetryCount, nextRetryAt, ex);
        } else {
            log.warn("Outbox 事件投递失败，等待退避重试: eventId={}, exchange={}, routingKey={}, retryCount={}, nextRetryAt={}",
                    event.id(), event.exchange(), event.routingKey(), nextRetryCount, nextRetryAt, ex);
        }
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
