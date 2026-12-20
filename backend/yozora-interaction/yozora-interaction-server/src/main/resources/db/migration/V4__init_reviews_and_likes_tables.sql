ALTER TABLE anime_stats
    ADD COLUMN rating_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN rating_sum BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_anime_stats_rating_count CHECK (rating_count >= 0),
    ADD CONSTRAINT chk_anime_stats_rating_sum CHECK (rating_sum >= 0);

COMMENT ON COLUMN anime_stats.rating_count IS '有效评分人数';
COMMENT ON COLUMN anime_stats.rating_sum IS '有效评分总和';

CREATE TABLE anime_reviews (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    score SMALLINT NOT NULL,
    content VARCHAR(1024),
    like_count INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'NORMAL',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_anime_reviews_score CHECK (score BETWEEN 1 AND 10),
    CONSTRAINT chk_anime_reviews_like_count CHECK (like_count >= 0)
);

CREATE UNIQUE INDEX uk_anime_reviews_user_anime
    ON anime_reviews (user_id, anime_id)
    WHERE status <> 'DELETED';

CREATE INDEX idx_anime_reviews_anime_hot
    ON anime_reviews (anime_id, like_count DESC, created_at DESC, id DESC)
    WHERE status = 'NORMAL' AND content IS NOT NULL;

CREATE INDEX idx_anime_reviews_anime_latest
    ON anime_reviews (anime_id, created_at DESC, id DESC)
    WHERE status = 'NORMAL' AND content IS NOT NULL;

CREATE INDEX idx_anime_reviews_anime_score
    ON anime_reviews (anime_id, score DESC, created_at DESC, id DESC)
    WHERE status = 'NORMAL' AND content IS NOT NULL;

CREATE INDEX idx_anime_reviews_user_updated
    ON anime_reviews (user_id, updated_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_anime_reviews_manage_created
    ON anime_reviews (created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_anime_reviews_manage_anime
    ON anime_reviews (anime_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

COMMENT ON TABLE anime_reviews IS '番剧评分与短评表';
COMMENT ON COLUMN anime_reviews.id IS '评价主键 ID';
COMMENT ON COLUMN anime_reviews.anime_id IS '所属番剧 ID';
COMMENT ON COLUMN anime_reviews.user_id IS '评价用户 ID';
COMMENT ON COLUMN anime_reviews.score IS '番剧评分 (1-10)';
COMMENT ON COLUMN anime_reviews.content IS '短评正文内容 (纯打分时为空)';
COMMENT ON COLUMN anime_reviews.like_count IS '点赞总数';
COMMENT ON COLUMN anime_reviews.status IS '评价治理状态';
COMMENT ON COLUMN anime_reviews.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN anime_reviews.updated_at IS '更新时间 (UTC)';

CREATE TABLE content_likes (
    user_id BIGINT NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    target_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, target_type, target_id)
);

COMMENT ON TABLE content_likes IS '用户互动内容通用点赞表';
COMMENT ON COLUMN content_likes.user_id IS '点赞用户 ID';
COMMENT ON COLUMN content_likes.target_type IS '点赞目标类型';
COMMENT ON COLUMN content_likes.target_id IS '点赞目标主键 ID';
COMMENT ON COLUMN content_likes.created_at IS '点赞时间 (UTC)';
