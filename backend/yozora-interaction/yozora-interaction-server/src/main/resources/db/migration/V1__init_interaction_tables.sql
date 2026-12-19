CREATE TABLE anime_stats (
    anime_id BIGINT PRIMARY KEY,
    favorite_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_anime_stats_favorite_count CHECK (favorite_count >= 0)
);

COMMENT ON TABLE anime_stats IS '番剧互动统计表';
COMMENT ON COLUMN anime_stats.anime_id IS '番剧 ID';
COMMENT ON COLUMN anime_stats.favorite_count IS '收藏人数';
COMMENT ON COLUMN anime_stats.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN anime_stats.updated_at IS '更新时间 (UTC)';

CREATE TABLE user_favorites (
    id BIGINT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    anime_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_user_favorites_user_anime UNIQUE (user_id, anime_id)
);

CREATE INDEX idx_user_favorites_user_created ON user_favorites (user_id, created_at DESC, id DESC);

COMMENT ON TABLE user_favorites IS '用户番剧收藏表';
COMMENT ON COLUMN user_favorites.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN user_favorites.user_id IS '用户 ID';
COMMENT ON COLUMN user_favorites.anime_id IS '番剧 ID';
COMMENT ON COLUMN user_favorites.created_at IS '收藏时间 (UTC)';
