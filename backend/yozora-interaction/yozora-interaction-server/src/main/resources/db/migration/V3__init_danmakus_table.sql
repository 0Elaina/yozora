ALTER TABLE anime_stats
    ADD COLUMN danmaku_count INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_anime_stats_danmaku_count CHECK (danmaku_count >= 0);

COMMENT ON COLUMN anime_stats.danmaku_count IS '可见弹幕总数';

CREATE TABLE danmakus (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    episode_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    time_ms INTEGER NOT NULL,
    mode VARCHAR(32) NOT NULL DEFAULT 'SCROLL',
    color VARCHAR(16) NOT NULL DEFAULT '#FFFFFF',
    content VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'NORMAL',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_danmakus_time_ms CHECK (time_ms >= 0)
);

CREATE INDEX idx_danmakus_episode_public
    ON danmakus (episode_id, id DESC)
    WHERE status = 'NORMAL';

CREATE INDEX idx_danmakus_manage_created
    ON danmakus (created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_danmakus_manage_episode
    ON danmakus (episode_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_danmakus_manage_anime
    ON danmakus (anime_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_danmakus_manage_user
    ON danmakus (user_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

COMMENT ON TABLE danmakus IS '分集点播时间轴弹幕表';
COMMENT ON COLUMN danmakus.id IS '弹幕主键 ID';
COMMENT ON COLUMN danmakus.anime_id IS '所属番剧 ID';
COMMENT ON COLUMN danmakus.episode_id IS '所属分集 ID';
COMMENT ON COLUMN danmakus.user_id IS '发送者用户 ID';
COMMENT ON COLUMN danmakus.time_ms IS '弹幕时间点 (毫秒)';
COMMENT ON COLUMN danmakus.mode IS '弹幕展示模式';
COMMENT ON COLUMN danmakus.color IS '弹幕颜色十六进制值';
COMMENT ON COLUMN danmakus.content IS '弹幕正文内容';
COMMENT ON COLUMN danmakus.status IS '弹幕治理状态';
COMMENT ON COLUMN danmakus.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN danmakus.updated_at IS '更新时间 (UTC)';
