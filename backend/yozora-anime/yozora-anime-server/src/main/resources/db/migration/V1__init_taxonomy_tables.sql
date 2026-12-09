CREATE TABLE categories (
    id BIGINT PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(64) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_categories_code UNIQUE (code)
);
CREATE UNIQUE INDEX uk_categories_name_lower ON categories (LOWER(name));
CREATE INDEX idx_categories_status_sort ON categories (status, sort_order ASC, id ASC);
COMMENT ON TABLE categories IS '番剧分类表';
COMMENT ON COLUMN categories.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN categories.code IS '分类唯一编码';
COMMENT ON COLUMN categories.name IS '分类名称';
COMMENT ON COLUMN categories.sort_order IS '排序权重';
COMMENT ON COLUMN categories.status IS '启用状态';
COMMENT ON COLUMN categories.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN categories.updated_at IS '更新时间 (UTC)';
CREATE TABLE tags (
    id BIGINT PRIMARY KEY,
    name VARCHAR(64) NOT NULL,
    featured BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX uk_tags_name_lower ON tags (LOWER(name));
CREATE INDEX idx_tags_status_sort ON tags (status, featured DESC, sort_order ASC, id ASC);
COMMENT ON TABLE tags IS '番剧标签表';
COMMENT ON COLUMN tags.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN tags.name IS '标签名称';
COMMENT ON COLUMN tags.featured IS '是否推荐展示';
COMMENT ON COLUMN tags.sort_order IS '排序权重';
COMMENT ON COLUMN tags.status IS '启用状态';
COMMENT ON COLUMN tags.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN tags.updated_at IS '更新时间 (UTC)';