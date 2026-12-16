# 文件服务数据库设计（`yozora_file`）

本文档归档 `yozora-file` 服务在独立逻辑库 `yozora_file` 下已落地的表结构与索引定义。

---

## file_objects 表

存储所有通过 `yozora-file` 管理的通用对象存储文件元数据与上传/延迟物理清理生命周期状态。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `category` | `VARCHAR(32)` | `NOT NULL` | 文件大类：`IMAGE`=图片，`VIDEO`=视频 |
| `visibility` | `VARCHAR(32)` | `NOT NULL` | 访问可见性：`PUBLIC`=公开只读，`PRIVATE`=私有受控 |
| `bucket` | `VARCHAR(128)` | `NOT NULL` | 对象存储桶名称（如 `yozora-public` / `yozora-private`） |
| `object_key` | `VARCHAR(512)` | `NOT NULL` | 桶内对象相对路径（不含协议与域名，单文件格式 `<prefix>/yyyy/MM/<id>.<ext>`，分片上传格式 `<prefix>/yyyy/MM/<uuid>.<ext>`） |
| `original_name` | `VARCHAR(512)` | `NOT NULL` | 上传时的原始文件名（业务校验上限 255，库层放宽至 512 兜底） |
| `content_type` | `VARCHAR(128)` | `NOT NULL` | 文件 MIME 类型（确认后以魔数检测结果落定） |
| `file_size` | `BIGINT` | `NOT NULL` | 文件大小（字节，确认后以对象存储真实长度落定） |
| `etag` | `VARCHAR(128)` | — | 对象存储 ETag（去除双引号，上传确认前为空） |
| `status` | `VARCHAR(32)` | `NOT NULL` | 文件生命周期状态：`UPLOADING`=上传中，`AVAILABLE`=可用，`FAILED`=内容校验失败，`EXPIRED`=上传超时过期，`DELETED`=已逻辑删除 |
| `uploader_id` | `BIGINT` | `NOT NULL` | 上传者账号 ID |
| `uploader_type` | `VARCHAR(32)` | `NOT NULL` | 上传者账号类型：`USER`=普通用户，`ADMIN`=管理员 |
| `expires_at` | `TIMESTAMPTZ` | — | 预签名上传过期时间（UTC） |
| `bound_at` | `TIMESTAMPTZ` | — | 业务认领绑定时间（UTC，为空表示尚未被业务认领，超时由定时任务逻辑删除） |
| `deleted_at` | `TIMESTAMPTZ` | — | 逻辑删除时间（UTC） |
| `purged_at` | `TIMESTAMPTZ` | — | 底层对象存储物理清理完成时间（UTC，未清理前为空） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_file_objects_bucket_key` | 唯一约束 | `(bucket, object_key)` | 保证同存储桶内对象路径全局唯一，防止对象覆盖冲突 |
| `idx_file_objects_admin_query` | 普通索引 | `(status, category, visibility, created_at DESC)` | 支撑管理端分页检索按状态、大类、可见性筛选并按创建时间倒序展示 |
| `idx_file_objects_uploader_created` | 普通索引 | `(uploader_id, uploader_type, created_at DESC)` | 支撑按上传者检索文件列表与归属排查 |
| `idx_file_objects_uploading_expires` | 部分索引 | `(expires_at) WHERE status = 'UPLOADING'` | 专供定时清理任务快速扫描超过 `expires_at` 仍未确认的上传记录 |
| `idx_file_objects_available_unbound` | 部分索引 | `(created_at) WHERE status = 'AVAILABLE' AND bound_at IS NULL` | 专供定时清理任务按创建时间正序扫描超过宽限期仍未被业务认领的可用文件并互斥逻辑删除 |
| `idx_file_objects_deleted_unpurged` | 部分索引 | `(deleted_at) WHERE status = 'DELETED' AND purged_at IS NULL` | 专供定时物理清理任务扫描超过删除宽限期且未回收的已删对象 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| 逻辑关联（无外键） | `yozora_user` 账号体系 | `uploader_id`, `uploader_type` | 标识文件上传者归属，跨库不建物理外键 |
| 被逻辑引用（无外键） | `yozora_user` / `yozora_anime` 等下游业务表 | 下游业务表存 `file_id` + 冗余 `object_key` | 下游写时经 `yozora-file-api` 原子校验并认领（回写 `bound_at`），读时直接拼公开前缀零 RPC |

**建表 SQL**

```sql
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
    bound_at TIMESTAMPTZ,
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
CREATE INDEX idx_file_objects_available_unbound ON file_objects (created_at)
WHERE status = 'AVAILABLE'
    AND bound_at IS NULL;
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
COMMENT ON COLUMN file_objects.bound_at IS '业务认领绑定时间 (UTC)';
COMMENT ON COLUMN file_objects.deleted_at IS '逻辑删除时间 (UTC)';
COMMENT ON COLUMN file_objects.purged_at IS '底层对象物理清理时间 (UTC)';
COMMENT ON COLUMN file_objects.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN file_objects.updated_at IS '更新时间 (UTC)';
```

---

## file_upload_sessions 表

存储管理端大文件分片直传的独立上传会话元数据与生命周期状态（合片校验通过后才向 `file_objects` 写入正式资产记录并回写 `file_id`，已传分片明细直接由对象存储 `ListParts` 提供）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成，即 `sessionId`） |
| `bucket` | `VARCHAR(128)` | `NOT NULL` | 目标对象存储桶名称（固定私有桶 `yozora-private`） |
| `object_key` | `VARCHAR(512)` | `NOT NULL` | 桶内对象相对路径（`<prefix>/yyyy/MM/<32位uuid>.<ext>`，与数据库主键解耦） |
| `original_name` | `VARCHAR(512)` | `NOT NULL` | 上传时的原始文件名（业务校验上限 255，库层放宽至 512 兜底） |
| `content_type` | `VARCHAR(128)` | `NOT NULL` | 规范化的文件 MIME 类型 |
| `file_size` | `BIGINT` | `NOT NULL` | 初始化时声明的文件总大小（字节，合片后与真实体积严格比对） |
| `part_size` | `INTEGER` | `NOT NULL` | 服务端计算的单分片大小（字节，默认 10MB，大文件自动按需向上对齐） |
| `total_parts` | `INTEGER` | `NOT NULL` | 预期总分片数（范围 `1`~`10000`） |
| `upload_id` | `VARCHAR(256)` | `NOT NULL` | 对象存储侧分片上传会话标识（`CreateMultipartUpload` 返回） |
| `status` | `VARCHAR(32)` | `NOT NULL` | 上传会话状态：`INITIATED`=上传中，`COMPLETED`=已合片转正，`ABORTED`=已主动中止，`EXPIRED`=已超时过期，`FAILED`=合片校验失败 |
| `file_id` | `BIGINT` | — | 合片校验通过后落库生成的 `file_objects.id`（未完成前为空） |
| `uploader_id` | `BIGINT` | `NOT NULL` | 上传者账号 ID |
| `uploader_type` | `VARCHAR(32)` | `NOT NULL` | 上传者账号类型：`ADMIN`=管理员 |
| `expires_at` | `TIMESTAMPTZ` | `NOT NULL` | 上传会话过期时间（UTC，默认 24 小时） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_file_upload_sessions_bucket_key` | 唯一约束 | `(bucket, object_key)` | 保证同存储桶内分片目标路径唯一，防止对象覆盖冲突 |
| `idx_file_upload_sessions_initiated_expires` | 部分索引 | `(expires_at) WHERE status = 'INITIATED'` | 专供 `MultipartSessionCleanupTask` 按过期时间正序扫描超时未完成分片会话并中止回收 |
| `idx_file_upload_sessions_uploader_created` | 普通索引 | `(uploader_id, uploader_type, created_at DESC)` | 支撑按上传者检索分片上传会话与归属排查 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| 1:1（无外键，可选） | `file_objects`（同库 `yozora_file`） | `file_upload_sessions.file_id` → `file_objects.id` | 仅在合片且内容校验通过后于短事务内创建 `AVAILABLE` 资产记录并回写 `file_id`，支撑重复合片幂等返回 |
| 逻辑关联（无外键） | `yozora_user` 账号体系 | `uploader_id`, `uploader_type` | 标识会话发起者归属，跨库不建物理外键 |

**建表 SQL**

```sql
CREATE TABLE file_upload_sessions (
    id BIGINT PRIMARY KEY,
    bucket VARCHAR(128) NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    original_name VARCHAR(512) NOT NULL,
    content_type VARCHAR(128) NOT NULL,
    file_size BIGINT NOT NULL,
    part_size INTEGER NOT NULL,
    total_parts INTEGER NOT NULL,
    upload_id VARCHAR(256) NOT NULL,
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
COMMENT ON COLUMN file_upload_sessions.bucket IS '对象存储桶名称';
COMMENT ON COLUMN file_upload_sessions.object_key IS '桶内对象相对路径';
COMMENT ON COLUMN file_upload_sessions.original_name IS '上传时的原始文件名';
COMMENT ON COLUMN file_upload_sessions.content_type IS '文件 MIME 类型';
COMMENT ON COLUMN file_upload_sessions.file_size IS '声明的文件大小 (字节)';
COMMENT ON COLUMN file_upload_sessions.part_size IS '单分片大小 (字节)';
COMMENT ON COLUMN file_upload_sessions.total_parts IS '总分片数';
COMMENT ON COLUMN file_upload_sessions.upload_id IS '对象存储分片上传标识';
COMMENT ON COLUMN file_upload_sessions.status IS '上传会话状态';
COMMENT ON COLUMN file_upload_sessions.file_id IS '转正后关联的文件资产 ID';
COMMENT ON COLUMN file_upload_sessions.uploader_id IS '上传者账号 ID';
COMMENT ON COLUMN file_upload_sessions.uploader_type IS '上传者账号类型';
COMMENT ON COLUMN file_upload_sessions.expires_at IS '上传会话过期时间 (UTC)';
COMMENT ON COLUMN file_upload_sessions.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN file_upload_sessions.updated_at IS '更新时间 (UTC)';
```

---

## file_process_jobs 表

存储通用文件异步处理任务（当前支持 `VIDEO_HLS` 多清晰度转码）的调度状态、请求幂等键、公开桶产物目录前缀、结构化多态结果及延迟物理清理生命周期。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `job_type` | `VARCHAR(32)` | `NOT NULL` | 处理任务类型：`VIDEO_HLS`=视频多清晰度 HLS 转码 |
| `source_file_id` | `BIGINT` | `NOT NULL` | 源文件资产 ID（逻辑关联 `file_objects.id`） |
| `spec_key` | `VARCHAR(64)` | `NOT NULL` | 处理规格标识（如 `hls-abr-v1`） |
| `key` | `VARCHAR(128)` | — | 可选请求幂等键（非空时全局唯一，同参幂等复用，异参拒绝） |
| `status` | `VARCHAR(32)` | `NOT NULL` | 任务执行状态：`PENDING`=待执行，`PROCESSING`=处理中，`SUCCEEDED`=已成功，`FAILED`=已失败 |
| `attempt_count` | `INTEGER` | `NOT NULL, DEFAULT 0` | 累计执行尝试次数（每次乐观抢占递增 1） |
| `output_bucket` | `VARCHAR(128)` | `NOT NULL` | 产物输出对象存储桶名称（固定公开桶 `yozora-public`） |
| `output_prefix` | `VARCHAR(512)` | `NOT NULL` | 产物输出桶内目录前缀（格式 `<outputDirPrefix>/yyyy/MM/<jobId>/`，固定以 `/` 结尾） |
| `result` | `JSONB` | — | 任务成功产物结构化多态结果（由 `PgJsonbTypeHandler` 映射 `FileJobResult`，带 `type` 区分字段） |
| `error_message` | `TEXT` | — | 最近一次执行失败摘要（业务层截断上限 1000 字符） |
| `started_at` | `TIMESTAMPTZ` | — | 最近一次开始执行时间（UTC） |
| `finished_at` | `TIMESTAMPTZ` | — | 任务到达终态时间（UTC） |
| `deleted_at` | `TIMESTAMPTZ` | — | 逻辑删除时间（UTC，上游淘汰产物时回写，过宽限期后物理清理） |
| `purged_at` | `TIMESTAMPTZ` | — | 产物目录物理清理完成时间（UTC，未清理前为空） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_file_process_jobs_key` | 部分唯一索引 | `(key) WHERE key IS NOT NULL` | 保证非空请求幂等键全局唯一，支撑跨服务重试幂等查重与参数冲突拦截 |
| `uk_file_process_jobs_active_spec` | 部分唯一索引 | `(source_file_id, job_type, spec_key) WHERE status IN ('PENDING', 'PROCESSING') AND deleted_at IS NULL` | 限制同一原片同类型同规格同时最多 1 个进行中任务，防止并发重复消耗转码算力 |
| `idx_file_process_jobs_admin_query` | 部分普通索引 | `(status, job_type, created_at DESC, id DESC) WHERE deleted_at IS NULL` | 支撑管理端任务分页检索按状态、任务类型筛选并按创建时间倒序展示 |
| `idx_file_process_jobs_source_created` | 部分普通索引 | `(source_file_id, created_at DESC, id DESC) WHERE deleted_at IS NULL` | 支撑按源文件 ID 检索历史与当前处理任务列表 |
| `idx_file_process_jobs_stale_processing` | 部分普通索引 | `(started_at) WHERE status = 'PROCESSING'` | 专供 `FileJobCleanupTask` 按开始时间正序扫描超时僵死的处理中任务并批量转失败 |
| `idx_file_process_jobs_deleted_unpurged` | 部分普通索引 | `(deleted_at) WHERE deleted_at IS NOT NULL AND purged_at IS NULL` | 专供 `FileJobCleanupTask` 按删除时间正序扫描超过宽限期且未回收产物目录的已删任务 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（无外键） | `file_objects`（同库 `yozora_file`） | `file_process_jobs.source_file_id` → `file_objects.id` | 创建任务时在事务内通过 `batchClaimFiles` 行锁校验原片可用并原子认领 `bound_at` |
| 被逻辑引用（无外键） | `yozora_anime` 等下游业务表 | 下游业务表存 `job_id` 并订阅 `yozora.file.events` | 下游通过内部接口建任务与淘汰产物，按 `jobId` 幂等消费终态 MQ 事件 |

**建表 SQL**

```sql
CREATE TABLE file_process_jobs (
    id BIGINT PRIMARY KEY,
    job_type VARCHAR(32) NOT NULL,
    source_file_id BIGINT NOT NULL,
    spec_key VARCHAR(64) NOT NULL,
    key VARCHAR(128),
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

CREATE UNIQUE INDEX uk_file_process_jobs_key ON file_process_jobs (key)
WHERE key IS NOT NULL;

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
COMMENT ON COLUMN file_process_jobs.key IS '请求幂等键';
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
```
