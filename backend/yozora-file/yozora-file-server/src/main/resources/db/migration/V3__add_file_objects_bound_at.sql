ALTER TABLE file_objects
    ADD COLUMN bound_at TIMESTAMPTZ;

-- 回填存量可用资产的认领时间，避免升级后将历史已绑定文件误判为未认领孤儿
UPDATE file_objects
SET bound_at = created_at
WHERE status = 'AVAILABLE'
  AND bound_at IS NULL;

CREATE INDEX idx_file_objects_available_unbound ON file_objects (created_at)
WHERE status = 'AVAILABLE'
  AND bound_at IS NULL;

COMMENT ON COLUMN file_objects.bound_at IS '业务认领绑定时间 (UTC)';
