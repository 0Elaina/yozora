CREATE TABLE episodes (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    episode_type VARCHAR(32) NOT NULL DEFAULT 'MAIN',
    episode_number VARCHAR(32) NOT NULL,
    title VARCHAR(256),
    original_title VARCHAR(256),
    summary TEXT,
    air_date DATE,
    duration_seconds INTEGER,
    sort_order INTEGER NOT NULL DEFAULT 0,
    publish_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX uk_episodes_anime_type_number ON episodes (
    anime_id,
    episode_type,
    LOWER(episode_number)
)
WHERE deleted_at IS NULL;
CREATE INDEX idx_episodes_public_list ON episodes (anime_id, sort_order ASC, id ASC)
WHERE deleted_at IS NULL
    AND publish_status = 'PUBLISHED';
CREATE INDEX idx_episodes_admin_list ON episodes (anime_id, sort_order ASC, id ASC)
WHERE deleted_at IS NULL;
COMMENT ON TABLE episodes IS '番剧分集表';
COMMENT ON COLUMN episodes.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN episodes.anime_id IS '所属番剧 ID';
COMMENT ON COLUMN episodes.episode_type IS '分集类型';
COMMENT ON COLUMN episodes.episode_number IS '分集编号';
COMMENT ON COLUMN episodes.title IS '分集标题';
COMMENT ON COLUMN episodes.original_title IS '分集原名';
COMMENT ON COLUMN episodes.summary IS '分集简介';
COMMENT ON COLUMN episodes.air_date IS '首播日期';
COMMENT ON COLUMN episodes.duration_seconds IS '分集时长 (秒)';
COMMENT ON COLUMN episodes.sort_order IS '排序权重';
COMMENT ON COLUMN episodes.publish_status IS '平台上下架状态';
COMMENT ON COLUMN episodes.deleted_at IS '逻辑删除时间 (UTC)';
COMMENT ON COLUMN episodes.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN episodes.updated_at IS '更新时间 (UTC)';