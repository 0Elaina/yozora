-- 开发环境可重置演示数据：yozora_file（清空文件资产、分片上传会话与转码任务记录）

BEGIN;

TRUNCATE TABLE
    file_process_jobs,
    file_upload_sessions,
    file_objects;

COMMIT;
