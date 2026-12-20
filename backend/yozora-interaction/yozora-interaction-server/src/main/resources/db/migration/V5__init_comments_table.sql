ALTER TABLE anime_stats
    ADD COLUMN comment_count INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_anime_stats_comment_count CHECK (comment_count >= 0);

COMMENT ON COLUMN anime_stats.comment_count IS '可见主楼评论总数';

CREATE TABLE comments (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    target_id BIGINT NOT NULL,
    root_id BIGINT,
    parent_id BIGINT,
    reply_to_user_id BIGINT,
    user_id BIGINT NOT NULL,
    content VARCHAR(2048) NOT NULL,
    reply_count INTEGER NOT NULL DEFAULT 0,
    like_count INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'NORMAL',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_comments_reply_count CHECK (reply_count >= 0),
    CONSTRAINT chk_comments_like_count CHECK (like_count >= 0)
);

CREATE INDEX idx_comments_target_hot
    ON comments (target_type, target_id, like_count DESC, created_at DESC, id DESC)
    WHERE root_id IS NULL AND status = 'NORMAL';

CREATE INDEX idx_comments_target_latest
    ON comments (target_type, target_id, created_at DESC, id DESC)
    WHERE root_id IS NULL AND status = 'NORMAL';

CREATE INDEX idx_comments_root_replies
    ON comments (root_id, created_at ASC, id ASC)
    WHERE root_id IS NOT NULL AND status = 'NORMAL';

CREATE INDEX idx_comments_root_active
    ON comments (root_id)
    WHERE root_id IS NOT NULL AND status <> 'DELETED';

CREATE INDEX idx_comments_user_created
    ON comments (user_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_comments_manage_created
    ON comments (created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_comments_manage_anime
    ON comments (anime_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

COMMENT ON TABLE comments IS '番剧讨论区与分集评论表';
COMMENT ON COLUMN comments.id IS '评论主键 ID';
COMMENT ON COLUMN comments.anime_id IS '所属番剧 ID';
COMMENT ON COLUMN comments.target_type IS '挂载目标类型';
COMMENT ON COLUMN comments.target_id IS '挂载目标主键 ID';
COMMENT ON COLUMN comments.root_id IS '所属主楼评论 ID (主楼为空)';
COMMENT ON COLUMN comments.parent_id IS '直接回复的父评论 ID (主楼为空)';
COMMENT ON COLUMN comments.reply_to_user_id IS '被回复评论作者用户 ID (主楼为空)';
COMMENT ON COLUMN comments.user_id IS '发表用户 ID';
COMMENT ON COLUMN comments.content IS '评论正文内容';
COMMENT ON COLUMN comments.reply_count IS '正常子回复总数 (仅主楼维护)';
COMMENT ON COLUMN comments.like_count IS '点赞总数';
COMMENT ON COLUMN comments.status IS '评论治理状态';
COMMENT ON COLUMN comments.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN comments.updated_at IS '更新时间 (UTC)';
