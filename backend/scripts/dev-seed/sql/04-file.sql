-- 开发环境可重置演示数据：yozora_file
-- 不直接 TRUNCATE file_objects 避免 RustFS 对象永久失管；
-- 保留管理员引用的头像文件，将其余文件标记为已过宽限期软删，
-- 服务重启后由 FileCleanupTask 自动完成 RustFS 物理回收；未完成分片由私有桶 S3 生命周期自动中止。
-- 调用方需通过 psql -v admin_avatar_ids='0'（或逗号分隔正整数列表）传入受保护文件 ID。

BEGIN;

UPDATE file_objects
SET status = 'DELETED',
    deleted_at = COALESCE(deleted_at, CURRENT_TIMESTAMP - INTERVAL '48 hours'),
    updated_at = CURRENT_TIMESTAMP
WHERE purged_at IS NULL
  AND id NOT IN (:admin_avatar_ids);

DELETE FROM file_upload_sessions;

TRUNCATE TABLE outbox_events;

COMMIT;
