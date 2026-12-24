-- V6: 重构分集视频表以移除跨服务 job_id 与 cleaned_at 耦合，新增通用 outbox_events

-- 1. 改造 episode_videos：移除 job_id / cleaned_at，补充防乱序尝试次数 attempt_count 与 HLS 输出前缀 output_prefix
DROP INDEX IF EXISTS uk_episode_videos_job_id;
DROP INDEX IF EXISTS idx_episode_videos_pending_cleanup;

ALTER TABLE episode_videos
    ADD COLUMN IF NOT EXISTS attempt_count INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS output_prefix VARCHAR(512);

UPDATE episode_videos
SET output_prefix = COALESCE(
        NULLIF(regexp_replace(COALESCE(master_playlist_key, ''), '[^/]+$', ''), ''),
        'hls/' || to_char(created_at AT TIME ZONE 'UTC', 'YYYY/MM') || '/' || id || '/'
    )
WHERE output_prefix IS NULL;

ALTER TABLE episode_videos
    ALTER COLUMN output_prefix SET NOT NULL,
    DROP COLUMN IF EXISTS job_id,
    DROP COLUMN IF EXISTS cleaned_at,
    ADD CONSTRAINT uk_episode_videos_source_file UNIQUE (source_file_id);

CREATE INDEX idx_episode_videos_admin_list ON episode_videos (status, created_at DESC, id DESC)
WHERE deleted_at IS NULL;

COMMENT ON COLUMN episode_videos.attempt_count IS '累计转码尝试次数 (兼作回调防乱序围栏版本号)';
COMMENT ON COLUMN episode_videos.output_prefix IS '公开桶 HLS 转码产物目录前缀';

-- 2. 新建通用 Transactional Outbox 事件表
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
