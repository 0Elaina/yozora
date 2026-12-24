package com.nep.yozora.common.outbox.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import com.nep.yozora.common.outbox.model.OutboxEvent;
import com.nep.yozora.common.outbox.model.OutboxStatus;

import lombok.RequiredArgsConstructor;

/**
 * Outbox 事件表 JDBC 仓储（与 MyBatis-Plus 共享同一 Spring 事务连接，支持 PG SKIP LOCKED 短事务租约抢占）
 */
@RequiredArgsConstructor
public class OutboxEventRepository {

    private static final RowMapper<OutboxEvent> ROW_MAPPER = OutboxEventRepository::mapRow;

    private static final String SQL_INSERT = """
            INSERT INTO outbox_events (
                id, exchange, routing_key, event_type, payload, request_id,
                status, retry_count, next_retry_at, created_at
            ) VALUES (
                ?, ?, ?, ?, CAST(? AS jsonb), ?,
                ?, ?, ?, ?
            )
            """;

    private static final String SQL_CLAIM_DUE_BATCH = """
            UPDATE outbox_events
            SET next_retry_at = ?
            WHERE id IN (
                SELECT id
                FROM outbox_events
                WHERE status = 'PENDING'
                  AND next_retry_at <= ?
                ORDER BY next_retry_at ASC, id ASC
                LIMIT ?
                FOR UPDATE SKIP LOCKED
            )
            RETURNING id, exchange, routing_key, event_type, payload::text AS payload,
                      request_id, status, retry_count, next_retry_at, last_error, sent_at, created_at
            """;

    private static final String SQL_CLAIM_BY_ID = """
            UPDATE outbox_events
            SET next_retry_at = ?
            WHERE id IN (
                SELECT id
                FROM outbox_events
                WHERE id = ?
                  AND status = 'PENDING'
                  AND next_retry_at <= ?
                FOR UPDATE SKIP LOCKED
            )
            RETURNING id, exchange, routing_key, event_type, payload::text AS payload,
                      request_id, status, retry_count, next_retry_at, last_error, sent_at, created_at
            """;

    private static final String SQL_MARK_SENT = """
            UPDATE outbox_events
            SET status = 'SENT',
                sent_at = ?,
                last_error = NULL
            WHERE id = ?
              AND status = 'PENDING'
            """;

    private static final String SQL_MARK_RETRY = """
            UPDATE outbox_events
            SET retry_count = ?,
                next_retry_at = ?,
                last_error = ?
            WHERE id = ?
              AND status = 'PENDING'
            """;

    private static final String SQL_MARK_DEAD = """
            UPDATE outbox_events
            SET status = 'DEAD',
                retry_count = ?,
                last_error = ?
            WHERE id = ?
              AND status = 'PENDING'
            """;

    private static final String SQL_DELETE_SENT_BEFORE = """
            DELETE FROM outbox_events
            WHERE id IN (
                SELECT id
                FROM outbox_events
                WHERE status = 'SENT'
                  AND sent_at < ?
                ORDER BY sent_at ASC
                LIMIT ?
            )
            """;

    private final JdbcTemplate jdbcTemplate;

    /**
     * 在当前事务内插入待投递 Outbox 事件
     *
     * @param event Outbox 事件实体
     */
    public void insert(OutboxEvent event) {
        jdbcTemplate.update(
                SQL_INSERT,
                event.id(),
                event.exchange(),
                event.routingKey(),
                event.eventType(),
                event.payloadJson(),
                event.requestId(),
                event.status().name(),
                event.retryCount(),
                event.nextRetryAt(),
                event.createdAt());
    }

    /**
     * 按租约原子抢占一批已到期的待投递事件
     *
     * @param now        当前时间 (UTC)
     * @param leaseUntil 租约截止时间 (UTC)
     * @param limit      单批最大条数
     * @return 抢占成功的事件列表
     */
    public List<OutboxEvent> claimDueBatch(OffsetDateTime now, OffsetDateTime leaseUntil, int limit) {
        return jdbcTemplate.query(SQL_CLAIM_DUE_BATCH, ROW_MAPPER, leaseUntil, now, limit);
    }

    /**
     * 按主键租约抢占单条待投递事件（供事务提交后即时快发使用）
     *
     * @param id         事件主键 ID
     * @param now        当前时间 (UTC)
     * @param leaseUntil 租约截止时间 (UTC)
     * @return 抢占成功时返回事件，已被其他线程抢占或已投递时返回空
     */
    public Optional<OutboxEvent> claimById(Long id, OffsetDateTime now, OffsetDateTime leaseUntil) {
        List<OutboxEvent> rows = jdbcTemplate.query(SQL_CLAIM_BY_ID, ROW_MAPPER, leaseUntil, id, now);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    /**
     * 将已确认投递的事件标记为 SENT
     *
     * @param id     事件主键 ID
     * @param sentAt 投递确认时间 (UTC)
     * @return 更新行数
     */
    public int markSent(Long id, OffsetDateTime sentAt) {
        return jdbcTemplate.update(SQL_MARK_SENT, sentAt, id);
    }

    /**
     * 递增重试计数并推迟下次投递时间
     *
     * @param id          事件主键 ID
     * @param retryCount  更新后的累计重试次数
     * @param nextRetryAt 下次允许投递时间 (UTC)
     * @param lastError   最近失败原因摘要
     * @return 更新行数
     */
    public int markRetry(Long id, int retryCount, OffsetDateTime nextRetryAt, String lastError) {
        return jdbcTemplate.update(SQL_MARK_RETRY, retryCount, nextRetryAt, lastError, id);
    }

    /**
     * 将超过最大重试上限的事件标记为 DEAD
     *
     * @param id         事件主键 ID
     * @param retryCount 最终重试次数
     * @param lastError  最近失败原因摘要
     * @return 更新行数
     */
    public int markDead(Long id, int retryCount, String lastError) {
        return jdbcTemplate.update(SQL_MARK_DEAD, retryCount, lastError, id);
    }

    /**
     * 分批物理清理早于截止时间的已投递历史事件
     *
     * @param cutoff    保留截止时间 (UTC)
     * @param batchSize 单批最大删除条数
     * @return 实际删除条数
     */
    public int deleteSentBefore(OffsetDateTime cutoff, int batchSize) {
        return jdbcTemplate.update(SQL_DELETE_SENT_BEFORE, cutoff, batchSize);
    }

    private static OutboxEvent mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new OutboxEvent(
                rs.getLong("id"),
                rs.getString("exchange"),
                rs.getString("routing_key"),
                rs.getString("event_type"),
                rs.getString("payload"),
                rs.getString("request_id"),
                OutboxStatus.valueOf(rs.getString("status")),
                rs.getInt("retry_count"),
                rs.getObject("next_retry_at", OffsetDateTime.class),
                rs.getString("last_error"),
                rs.getObject("sent_at", OffsetDateTime.class),
                rs.getObject("created_at", OffsetDateTime.class));
    }
}
