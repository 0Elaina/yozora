CREATE TABLE episode_progresses (
    user_id BIGINT NOT NULL,
    episode_id BIGINT NOT NULL,
    anime_id BIGINT NOT NULL,
    progress_seconds INTEGER NOT NULL DEFAULT 0,
    duration_seconds INTEGER NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    watched_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, episode_id),
    CONSTRAINT chk_episode_progresses_progress CHECK (progress_seconds >= 0),
    CONSTRAINT chk_episode_progresses_duration CHECK (duration_seconds > 0)
);

CREATE INDEX idx_episode_progresses_user_anime ON episode_progresses (user_id, anime_id);

COMMENT ON TABLE episode_progresses IS '用户分集播放进度表';
COMMENT ON COLUMN episode_progresses.user_id IS '用户 ID';
COMMENT ON COLUMN episode_progresses.episode_id IS '分集 ID';
COMMENT ON COLUMN episode_progresses.anime_id IS '所属番剧 ID';
COMMENT ON COLUMN episode_progresses.progress_seconds IS '播放进度 (秒)';
COMMENT ON COLUMN episode_progresses.duration_seconds IS '视频总时长快照 (秒)';
COMMENT ON COLUMN episode_progresses.completed IS '是否已看完';
COMMENT ON COLUMN episode_progresses.watched_at IS '最近观看时间 (UTC)';
COMMENT ON COLUMN episode_progresses.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN episode_progresses.updated_at IS '更新时间 (UTC)';

CREATE TABLE watch_histories (
    user_id BIGINT NOT NULL,
    anime_id BIGINT NOT NULL,
    episode_id BIGINT NOT NULL,
    progress_seconds INTEGER NOT NULL DEFAULT 0,
    duration_seconds INTEGER NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    watched_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, anime_id),
    CONSTRAINT chk_watch_histories_progress CHECK (progress_seconds >= 0),
    CONSTRAINT chk_watch_histories_duration CHECK (duration_seconds > 0)
);

CREATE INDEX idx_watch_histories_user_watched ON watch_histories (user_id, watched_at DESC, anime_id DESC);

COMMENT ON TABLE watch_histories IS '用户番剧观看历史表';
COMMENT ON COLUMN watch_histories.user_id IS '用户 ID';
COMMENT ON COLUMN watch_histories.anime_id IS '番剧 ID';
COMMENT ON COLUMN watch_histories.episode_id IS '最近观看分集 ID';
COMMENT ON COLUMN watch_histories.progress_seconds IS '播放进度 (秒)';
COMMENT ON COLUMN watch_histories.duration_seconds IS '视频总时长快照 (秒)';
COMMENT ON COLUMN watch_histories.completed IS '该集是否已看完';
COMMENT ON COLUMN watch_histories.watched_at IS '最近观看时间 (UTC)';
COMMENT ON COLUMN watch_histories.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN watch_histories.updated_at IS '更新时间 (UTC)';
