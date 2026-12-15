CREATE TABLE file_process_jobs (
    id BIGINT PRIMARY KEY,
    job_type VARCHAR(32) NOT NULL,
    source_file_id BIGINT NOT NULL,
    spec_key VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(128),
    status VARCHAR(32) NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    output_bucket VARCHAR(128) NOT NULL,
    output_prefix VARCHAR(512) NOT NULL,
    result JSONB,
    error_message TEXT,
    started_at TIMESTAMPTZ,
    finished_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    purged_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uk_file_process_jobs_idempotency ON file_process_jobs (idempotency_key)
WHERE idempotency_key IS NOT NULL;

CREATE UNIQUE INDEX uk_file_process_jobs_active_spec ON file_process_jobs (source_file_id, job_type, spec_key)
WHERE status IN ('PENDING', 'PROCESSING')
    AND deleted_at IS NULL;

CREATE INDEX idx_file_process_jobs_admin_query ON file_process_jobs (status, job_type, created_at DESC, id DESC)
WHERE deleted_at IS NULL;

CREATE INDEX idx_file_process_jobs_source_created ON file_process_jobs (source_file_id, created_at DESC, id DESC)
WHERE deleted_at IS NULL;

CREATE INDEX idx_file_process_jobs_stale_processing ON file_process_jobs (started_at)
WHERE status = 'PROCESSING';

CREATE INDEX idx_file_process_jobs_deleted_unpurged ON file_process_jobs (deleted_at)
WHERE deleted_at IS NOT NULL
    AND purged_at IS NULL;

COMMENT ON TABLE file_process_jobs IS '文件异步处理任务表';
COMMENT ON COLUMN file_process_jobs.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN file_process_jobs.job_type IS '处理任务类型';
COMMENT ON COLUMN file_process_jobs.source_file_id IS '源文件资产 ID';
COMMENT ON COLUMN file_process_jobs.spec_key IS '处理规格标识';
COMMENT ON COLUMN file_process_jobs.idempotency_key IS '请求幂等键';
COMMENT ON COLUMN file_process_jobs.status IS '任务执行状态';
COMMENT ON COLUMN file_process_jobs.attempt_count IS '累计执行尝试次数';
COMMENT ON COLUMN file_process_jobs.output_bucket IS '产物输出对象存储桶名称';
COMMENT ON COLUMN file_process_jobs.output_prefix IS '产物输出桶内目录前缀';
COMMENT ON COLUMN file_process_jobs.result IS '任务成功产物结构化结果';
COMMENT ON COLUMN file_process_jobs.error_message IS '最近一次执行失败摘要';
COMMENT ON COLUMN file_process_jobs.started_at IS '最近一次开始执行时间 (UTC)';
COMMENT ON COLUMN file_process_jobs.finished_at IS '任务到达终态时间 (UTC)';
COMMENT ON COLUMN file_process_jobs.deleted_at IS '逻辑删除时间 (UTC)';
COMMENT ON COLUMN file_process_jobs.purged_at IS '产物目录物理清理完成时间 (UTC)';
COMMENT ON COLUMN file_process_jobs.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN file_process_jobs.updated_at IS '更新时间 (UTC)';
