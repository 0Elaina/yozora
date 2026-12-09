CREATE TABLE animes (
    id BIGINT PRIMARY KEY,
    title VARCHAR(256) NOT NULL,
    original_title VARCHAR(256),
    aliases JSONB NOT NULL DEFAULT '[]'::jsonb,
    summary TEXT,
    category_id BIGINT NOT NULL,
    cover_file_id BIGINT,
    cover_object_key VARCHAR(512),
    banner_file_id BIGINT,
    banner_object_key VARCHAR(512),
    studio VARCHAR(128),
    region VARCHAR(32),
    release_date DATE,
    release_year SMALLINT,
    release_season VARCHAR(32),
    broadcast_weekday VARCHAR(32),
    total_episodes INTEGER,
    broadcast_status VARCHAR(32) NOT NULL DEFAULT 'UPCOMING',
    publish_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_animes_public_latest ON animes (
    release_date DESC NULLS LAST,
    release_year DESC NULLS LAST,
    id DESC
)
WHERE deleted_at IS NULL
    AND publish_status = 'PUBLISHED';
CREATE INDEX idx_animes_public_filter ON animes (
    category_id,
    release_year,
    release_season,
    region,
    broadcast_status
)
WHERE deleted_at IS NULL
    AND publish_status = 'PUBLISHED';
CREATE INDEX idx_animes_calendar ON animes (
    broadcast_weekday,
    release_date DESC NULLS LAST,
    id DESC
)
WHERE deleted_at IS NULL
    AND publish_status = 'PUBLISHED'
    AND broadcast_status = 'AIRING'
    AND broadcast_weekday IS NOT NULL;
CREATE INDEX idx_animes_admin_query ON animes (
    publish_status,
    category_id,
    created_at DESC,
    id DESC
)
WHERE deleted_at IS NULL;
CREATE INDEX idx_animes_category_active ON animes (category_id)
WHERE deleted_at IS NULL;
COMMENT ON TABLE animes IS '番剧主表';
COMMENT ON COLUMN animes.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN animes.title IS '番剧中文标题';
COMMENT ON COLUMN animes.original_title IS '番剧原名';
COMMENT ON COLUMN animes.aliases IS '番剧别名列表';
COMMENT ON COLUMN animes.summary IS '番剧简介';
COMMENT ON COLUMN animes.category_id IS '所属主分类 ID';
COMMENT ON COLUMN animes.cover_file_id IS '封面文件 ID';
COMMENT ON COLUMN animes.cover_object_key IS '封面对象相对路径';
COMMENT ON COLUMN animes.banner_file_id IS '头图文件 ID';
COMMENT ON COLUMN animes.banner_object_key IS '头图对象相对路径';
COMMENT ON COLUMN animes.studio IS '动画制作公司';
COMMENT ON COLUMN animes.region IS '制作国家或地区';
COMMENT ON COLUMN animes.release_date IS '首播或上映日期';
COMMENT ON COLUMN animes.release_year IS '首播年份';
COMMENT ON COLUMN animes.release_season IS '放送季度';
COMMENT ON COLUMN animes.broadcast_weekday IS '周更放送星期';
COMMENT ON COLUMN animes.total_episodes IS '总集数';
COMMENT ON COLUMN animes.broadcast_status IS '连载放送状态';
COMMENT ON COLUMN animes.publish_status IS '平台上下架状态';
COMMENT ON COLUMN animes.deleted_at IS '逻辑删除时间 (UTC)';
COMMENT ON COLUMN animes.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN animes.updated_at IS '更新时间 (UTC)';
CREATE TABLE anime_tags (
    anime_id BIGINT NOT NULL,
    tag_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (anime_id, tag_id)
);
CREATE INDEX idx_anime_tags_tag_anime ON anime_tags (tag_id, anime_id);
COMMENT ON TABLE anime_tags IS '番剧标签关联表';
COMMENT ON COLUMN anime_tags.anime_id IS '番剧 ID';
COMMENT ON COLUMN anime_tags.tag_id IS '标签 ID';
COMMENT ON COLUMN anime_tags.created_at IS '关联创建时间 (UTC)';