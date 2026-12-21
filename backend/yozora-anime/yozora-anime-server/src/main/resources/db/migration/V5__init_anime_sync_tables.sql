CREATE TABLE anime_external_mappings (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    source VARCHAR(32) NOT NULL,
    external_id VARCHAR(64) NOT NULL,
    external_url VARCHAR(512),
    auto_sync_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    episode_sync_offset INTEGER NOT NULL DEFAULT 0,
    last_sync_status VARCHAR(32),
    last_sync_error VARCHAR(500),
    last_synced_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_anime_external_source_id UNIQUE (source, external_id),
    CONSTRAINT uk_anime_external_anime_source UNIQUE (anime_id, source)
);

CREATE INDEX idx_anime_external_auto_sync
    ON anime_external_mappings (source, auto_sync_enabled, last_synced_at ASC NULLS FIRST, id ASC);

COMMENT ON TABLE anime_external_mappings IS '番剧外部数据源映射表';
COMMENT ON COLUMN anime_external_mappings.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN anime_external_mappings.anime_id IS '本站番剧 ID';
COMMENT ON COLUMN anime_external_mappings.source IS '外部数据源标识';
COMMENT ON COLUMN anime_external_mappings.external_id IS '外部源条目 ID';
COMMENT ON COLUMN anime_external_mappings.external_url IS '外部源详情页链接';
COMMENT ON COLUMN anime_external_mappings.auto_sync_enabled IS '是否允许定时自动追更';
COMMENT ON COLUMN anime_external_mappings.episode_sync_offset IS '分集增量拉取分页游标偏移';
COMMENT ON COLUMN anime_external_mappings.last_sync_status IS '最近一次同步结果状态';
COMMENT ON COLUMN anime_external_mappings.last_sync_error IS '最近一次同步失败原因';
COMMENT ON COLUMN anime_external_mappings.last_synced_at IS '最近一次同步时间 (UTC)';
COMMENT ON COLUMN anime_external_mappings.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN anime_external_mappings.updated_at IS '更新时间 (UTC)';

CREATE TABLE episode_external_mappings (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    episode_id BIGINT NOT NULL,
    source VARCHAR(32) NOT NULL,
    external_episode_id VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_episode_external_source_id UNIQUE (source, external_episode_id),
    CONSTRAINT uk_episode_external_episode_source UNIQUE (episode_id, source)
);

CREATE INDEX idx_episode_external_anime_source
    ON episode_external_mappings (anime_id, source);

COMMENT ON TABLE episode_external_mappings IS '分集外部数据源映射表';
COMMENT ON COLUMN episode_external_mappings.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN episode_external_mappings.anime_id IS '所属本站番剧 ID';
COMMENT ON COLUMN episode_external_mappings.episode_id IS '本站分集 ID';
COMMENT ON COLUMN episode_external_mappings.source IS '外部数据源标识';
COMMENT ON COLUMN episode_external_mappings.external_episode_id IS '外部源分集 ID';
COMMENT ON COLUMN episode_external_mappings.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN episode_external_mappings.updated_at IS '更新时间 (UTC)';
