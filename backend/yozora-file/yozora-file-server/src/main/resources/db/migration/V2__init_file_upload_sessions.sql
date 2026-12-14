CREATE TABLE file_upload_sessions (
    id BIGINT PRIMARY KEY,
    category VARCHAR(32) NOT NULL,
    visibility VARCHAR(32) NOT NULL,
    bucket VARCHAR(128) NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    original_name VARCHAR(512) NOT NULL,
    content_type VARCHAR(128) NOT NULL,
    file_size BIGINT NOT NULL,
    part_size INTEGER NOT NULL,
    total_parts INTEGER NOT NULL,
    s3_upload_id VARCHAR(256) NOT NULL,
    status VARCHAR(32) NOT NULL,
    file_id BIGINT,
    uploader_id BIGINT NOT NULL,
    uploader_type VARCHAR(32) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_file_upload_sessions_bucket_key UNIQUE (bucket, object_key)
);

CREATE INDEX idx_file_upload_sessions_initiated_expires ON file_upload_sessions (expires_at)
WHERE status = 'INITIATED';
CREATE INDEX idx_file_upload_sessions_uploader_created ON file_upload_sessions (uploader_id, uploader_type, created_at DESC);

COMMENT ON TABLE file_upload_sessions IS '分片上传会话表';
COMMENT ON COLUMN file_upload_sessions.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN file_upload_sessions.category IS '文件大类';
COMMENT ON COLUMN file_upload_sessions.visibility IS '访问可见性';
COMMENT ON COLUMN file_upload_sessions.bucket IS '对象存储桶名称';
COMMENT ON COLUMN file_upload_sessions.object_key IS '桶内对象相对路径';
COMMENT ON COLUMN file_upload_sessions.original_name IS '上传时的原始文件名';
COMMENT ON COLUMN file_upload_sessions.content_type IS '文件 MIME 类型';
COMMENT ON COLUMN file_upload_sessions.file_size IS '声明的文件大小 (字节)';
COMMENT ON COLUMN file_upload_sessions.part_size IS '单分片大小 (字节)';
COMMENT ON COLUMN file_upload_sessions.total_parts IS '总分片数';
COMMENT ON COLUMN file_upload_sessions.s3_upload_id IS 'S3 分片上传会话标识';
COMMENT ON COLUMN file_upload_sessions.status IS '上传会话状态';
COMMENT ON COLUMN file_upload_sessions.file_id IS '转正后关联的文件资产 ID';
COMMENT ON COLUMN file_upload_sessions.uploader_id IS '上传者账号 ID';
COMMENT ON COLUMN file_upload_sessions.uploader_type IS '上传者账号类型';
COMMENT ON COLUMN file_upload_sessions.expires_at IS '上传会话过期时间 (UTC)';
COMMENT ON COLUMN file_upload_sessions.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN file_upload_sessions.updated_at IS '更新时间 (UTC)';
