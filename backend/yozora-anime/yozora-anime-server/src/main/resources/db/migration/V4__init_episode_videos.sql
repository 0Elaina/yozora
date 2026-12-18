ALTER TABLE episodes
    ADD COLUMN active_video_id BIGINT;

ALTER TABLE episodes
    DROP COLUMN duration_seconds;

COMMENT ON COLUMN episodes.active_video_id IS '当前生效视频 ID';

CREATE TABLE episode_videos (
    id BIGINT PRIMARY KEY,
    episode_id BIGINT NOT NULL,
    source_file_id BIGINT NOT NULL,
    job_id BIGINT NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PROCESSING',
    duration_seconds INTEGER,
    source_width INTEGER,
    source_height INTEGER,
    master_playlist_key VARCHAR(512),
    variants JSONB NOT NULL DEFAULT '[]'::jsonb,
    error_message VARCHAR(1000),
    finished_at TIMESTAMPTZ,
    replaced_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    cleaned_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uk_episode_videos_job_id ON episode_videos (job_id);

CREATE UNIQUE INDEX uk_episode_videos_episode_processing ON episode_videos (episode_id)
WHERE status = 'PROCESSING'
    AND deleted_at IS NULL;

CREATE INDEX idx_episode_videos_episode_list ON episode_videos (episode_id, created_at DESC, id DESC)
WHERE deleted_at IS NULL;

CREATE INDEX idx_episode_videos_stale_processing ON episode_videos (updated_at ASC)
WHERE status = 'PROCESSING'
    AND deleted_at IS NULL;

CREATE INDEX idx_episode_videos_gc_replaced ON episode_videos (replaced_at ASC)
WHERE deleted_at IS NULL
    AND replaced_at IS NOT NULL;

CREATE INDEX idx_episode_videos_gc_failed ON episode_videos (finished_at ASC)
WHERE status = 'FAILED'
    AND deleted_at IS NULL;

CREATE INDEX idx_episode_videos_pending_cleanup ON episode_videos (deleted_at ASC)
WHERE deleted_at IS NOT NULL
    AND cleaned_at IS NULL;

COMMENT ON TABLE episode_videos IS '分集视频版本表';
COMMENT ON COLUMN episode_videos.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN episode_videos.episode_id IS '所属分集 ID';
COMMENT ON COLUMN episode_videos.source_file_id IS '私有原片文件 ID';
COMMENT ON COLUMN episode_videos.job_id IS '文件处理任务 ID';
COMMENT ON COLUMN episode_videos.status IS '视频处理状态';
COMMENT ON COLUMN episode_videos.duration_seconds IS '视频实际时长 (秒)';
COMMENT ON COLUMN episode_videos.source_width IS '原片宽度 (像素)';
COMMENT ON COLUMN episode_videos.source_height IS '原片高度 (像素)';
COMMENT ON COLUMN episode_videos.master_playlist_key IS 'HLS 主清单对象路径';
COMMENT ON COLUMN episode_videos.variants IS '多清晰度档位列表';
COMMENT ON COLUMN episode_videos.error_message IS '转码失败错误信息';
COMMENT ON COLUMN episode_videos.finished_at IS '转码完成时间 (UTC)';
COMMENT ON COLUMN episode_videos.replaced_at IS '淘汰进入冷却期时间 (UTC)';
COMMENT ON COLUMN episode_videos.deleted_at IS '逻辑删除时间 (UTC)';
COMMENT ON COLUMN episode_videos.cleaned_at IS '下游资产清理完成时间 (UTC)';
COMMENT ON COLUMN episode_videos.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN episode_videos.updated_at IS '更新时间 (UTC)';
