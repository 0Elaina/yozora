-- 开发环境可重置演示数据：yozora_file
-- 不直接 TRUNCATE 避免 RustFS 对象与 HLS 产物永久失管；
-- 保留管理员引用的头像文件，将其余文件与转码任务标记为已过宽限期软删，
-- 服务重启后由 FileCleanupTask 与 FileJobCleanupTask 自动完成 RustFS 物理回收。
-- 调用方需通过 psql -v admin_avatar_ids='0'（或逗号分隔正整数列表）传入受保护文件 ID。

BEGIN;

UPDATE file_objects
SET status = 'DELETED',
    deleted_at = COALESCE(deleted_at, CURRENT_TIMESTAMP - INTERVAL '48 hours'),
    updated_at = CURRENT_TIMESTAMP
WHERE purged_at IS NULL
  AND id NOT IN (:admin_avatar_ids);

UPDATE file_process_jobs
SET status = CASE WHEN status IN ('PENDING', 'PROCESSING') THEN 'FAILED' ELSE status END,
    deleted_at = COALESCE(deleted_at, CURRENT_TIMESTAMP - INTERVAL '48 hours'),
    updated_at = CURRENT_TIMESTAMP
WHERE purged_at IS NULL;

-- 保持 INITIATED 状态并提前 expires_at，交由 MultipartSessionCleanupTask 主动中止远端分片上传后再转 EXPIRED
UPDATE file_upload_sessions
SET expires_at = LEAST(expires_at, CURRENT_TIMESTAMP - INTERVAL '1 hour'),
    updated_at = CURRENT_TIMESTAMP
WHERE status = 'INITIATED';

COMMIT;
