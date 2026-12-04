CREATE TABLE file_objects (
    id BIGINT PRIMARY KEY,
    category VARCHAR(32) NOT NULL,
    visibility VARCHAR(32) NOT NULL,
    bucket VARCHAR(128) NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    original_name VARCHAR(512) NOT NULL,
    content_type VARCHAR(128) NOT NULL,
    file_size BIGINT NOT NULL,
    etag VARCHAR(128),
    status VARCHAR(32) NOT NULL,
    uploader_id BIGINT NOT NULL,
    uploader_type VARCHAR(32) NOT NULL,
    expires_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    purged_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_file_objects_bucket_key UNIQUE (bucket, object_key)
);
CREATE INDEX idx_file_objects_admin_query ON file_objects (status, category, visibility, created_at DESC);
CREATE INDEX idx_file_objects_uploader_created ON file_objects (uploader_id, uploader_type, created_at DESC);
CREATE INDEX idx_file_objects_uploading_expires ON file_objects (expires_at)
WHERE status = 'UPLOADING';
CREATE INDEX idx_file_objects_aborted_unpurged ON file_objects (updated_at)
WHERE status IN ('FAILED', 'EXPIRED')
    AND purged_at IS NULL;
CREATE INDEX idx_file_objects_deleted_unpurged ON file_objects (deleted_at)
WHERE status = 'DELETED'
    AND purged_at IS NULL;
COMMENT ON TABLE file_objects IS '通用文件资产表';
COMMENT ON COLUMN file_objects.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN file_objects.category IS '文件大类';
COMMENT ON COLUMN file_objects.visibility IS '访问可见性';
COMMENT ON COLUMN file_objects.bucket IS '对象存储桶名称';
COMMENT ON COLUMN file_objects.object_key IS '桶内对象相对路径';
COMMENT ON COLUMN file_objects.original_name IS '上传时的原始文件名';
COMMENT ON COLUMN file_objects.content_type IS '文件 MIME 类型';
COMMENT ON COLUMN file_objects.file_size IS '文件大小 (字节)';
COMMENT ON COLUMN file_objects.etag IS '对象存储 ETag';
COMMENT ON COLUMN file_objects.status IS '文件生命周期状态';
COMMENT ON COLUMN file_objects.uploader_id IS '上传者账号 ID';
COMMENT ON COLUMN file_objects.uploader_type IS '上传者账号类型';
COMMENT ON COLUMN file_objects.expires_at IS '预签名上传过期时间 (UTC)';
COMMENT ON COLUMN file_objects.deleted_at IS '逻辑删除时间 (UTC)';
COMMENT ON COLUMN file_objects.purged_at IS '底层对象物理清理时间 (UTC)';
COMMENT ON COLUMN file_objects.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN file_objects.updated_at IS '更新时间 (UTC)';