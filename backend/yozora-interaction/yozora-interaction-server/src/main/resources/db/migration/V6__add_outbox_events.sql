-- V6: 新增通用 Transactional Outbox 事件表

CREATE TABLE outbox_events (
    id BIGINT PRIMARY KEY,
    exchange VARCHAR(128) NOT NULL,
    routing_key VARCHAR(128) NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    payload JSONB NOT NULL,
    request_id VARCHAR(64),
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    retry_count INTEGER NOT NULL DEFAULT 0,
    next_retry_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_error VARCHAR(500),
    sent_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_outbox_events_pending_due ON outbox_events (next_retry_at ASC, id ASC)
WHERE status = 'PENDING';

CREATE INDEX idx_outbox_events_sent_cleanup ON outbox_events (sent_at ASC)
WHERE status = 'SENT';

COMMENT ON TABLE outbox_events IS '通用事务发件箱事件表';
COMMENT ON COLUMN outbox_events.id IS '主键 ID (雪花算法, 复用为 AMQP messageId)';
COMMENT ON COLUMN outbox_events.exchange IS '目标 RabbitMQ 交换机';
COMMENT ON COLUMN outbox_events.routing_key IS '目标路由键';
COMMENT ON COLUMN outbox_events.event_type IS '事件类型标识';
COMMENT ON COLUMN outbox_events.payload IS 'JSON 事件载荷';
COMMENT ON COLUMN outbox_events.request_id IS '链路追踪请求 ID';
COMMENT ON COLUMN outbox_events.status IS '投递状态';
COMMENT ON COLUMN outbox_events.retry_count IS '累计重试次数';
COMMENT ON COLUMN outbox_events.next_retry_at IS '下次允许投递或租约到期时间 (UTC)';
COMMENT ON COLUMN outbox_events.last_error IS '最近一次投递失败摘要';
COMMENT ON COLUMN outbox_events.sent_at IS 'Broker 确认投递时间 (UTC)';
COMMENT ON COLUMN outbox_events.created_at IS '创建时间 (UTC)';
