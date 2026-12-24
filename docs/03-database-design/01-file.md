# 文件服务数据库设计（`yozora_file`）

本文档归档 `yozora-file` 服务在独立逻辑库 `yozora_file` 下已落地的表结构与索引定义。

---

## file_objects 表

存储所有通过 `yozora-file` 校验转正后的正式对象存储文件元数据与延迟物理清理状态（单文件预签名直传意图暂存 Redis 并随 TTL 自动过期，不写入本表）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `category` | `VARCHAR(32)` | `NOT NULL` | 文件大类：`IMAGE`=图片，`VIDEO`=视频 |
| `visibility` | `VARCHAR(32)` | `NOT NULL` | 访问可见性：`PUBLIC`=公开只读，`PRIVATE`=私有受控 |
| `bucket` | `VARCHAR(128)` | `NOT NULL` | 对象存储桶名称（如 `yozora-public` / `yozora-private`） |
| `object_key` | `VARCHAR(512)` | `NOT NULL` | 桶内对象相对路径（不含协议与域名，单文件与分片上传统一为 `<prefix>/yyyy/MM/<32位uuid>.<ext>`，单文件确认转正时生成独立候选键防并发误删） |
| `original_name` | `VARCHAR(512)` | `NOT NULL` | 上传时的原始文件名（业务校验上限 255，库层放宽至 512 兜底） |
| `content_type` | `VARCHAR(128)` | `NOT NULL` | 文件 MIME 类型（以魔数检测结果落定） |
| `file_size` | `BIGINT` | `NOT NULL` | 文件大小（字节，以对象存储真实长度落定） |
| `etag` | `VARCHAR(128)` | — | 对象存储 ETag（去除双引号） |
| `status` | `VARCHAR(32)` | `NOT NULL` | 文件生命周期状态：`AVAILABLE`=可用，`DELETED`=已逻辑删除 |
| `uploader_id` | `BIGINT` | `NOT NULL` | 上传者账号 ID |
| `uploader_type` | `VARCHAR(32)` | `NOT NULL` | 上传者账号类型：`USER`=普通用户，`ADMIN`=管理员 |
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
| `idx_file_objects_available_unbound` | 部分索引 | `(created_at) WHERE status = 'AVAILABLE' AND bound_at IS NULL` | 专供 `FileCleanupTask` 按创建时间正序扫描超过宽限期仍未被业务认领的可用文件并互斥逻辑删除 |
| `idx_file_objects_deleted_unpurged` | 部分索引 | `(deleted_at) WHERE status = 'DELETED' AND purged_at IS NULL` | 专供 `FileCleanupTask` 扫描超过删除宽限期且未回收的已删对象 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| 逻辑关联（无外键） | `yozora_user` 账号体系 | `uploader_id`, `uploader_type` | 标识文件上传者归属，跨库不建物理外键 |
| 被逻辑引用（无外键） | `yozora_user` / `yozora_anime` 等下游业务表 | 下游业务表存 `file_id` + 冗余 `object_key` | 下游写时经 `yozora-file-api` 原子校验并一次性独占认领（仅允许 `bound_at IS NULL`，回写 `bound_at`），读时直接拼公开前缀零 RPC，替换/废弃时同事务走 Outbox 异步回收 |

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
    bound_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    purged_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_file_objects_bucket_key UNIQUE (bucket, object_key)
);

CREATE INDEX idx_file_objects_admin_query ON file_objects (status, category, visibility, created_at DESC);
CREATE INDEX idx_file_objects_uploader_created ON file_objects (uploader_id, uploader_type, created_at DESC);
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
COMMENT ON COLUMN file_objects.bound_at IS '业务认领绑定时间 (UTC)';
COMMENT ON COLUMN file_objects.deleted_at IS '逻辑删除时间 (UTC)';
COMMENT ON COLUMN file_objects.purged_at IS '底层对象物理清理时间 (UTC)';
COMMENT ON COLUMN file_objects.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN file_objects.updated_at IS '更新时间 (UTC)';
```

---

## file_upload_sessions 表

存储管理端大文件分片直传的独立上传会话元数据（精简为 `INITIATED`/`COMPLETED` 两态，取消或校验失败时直接删除会话行，未合并分片交由私有桶 S3 `AbortIncompleteMultipartUpload` 生命周期自动中止回收）。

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
| `status` | `VARCHAR(32)` | `NOT NULL` | 上传会话状态：`INITIATED`=上传中，`COMPLETED`=已合片转正 |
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
| `idx_file_upload_sessions_initiated_expires` | 部分索引 | `(expires_at) WHERE status = 'INITIATED'` | 支撑按过期时间扫描超时未完成分片会话记录 |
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

## outbox_events 表

通用事务发件箱事件表（由 `yozora-common-outbox` 统一读写与中继），确保 `yozora-file` 无状态转码 Worker 产出的 `VideoTranscodeFinishedEvent` 在 RabbitMQ 瞬断时绝不丢失。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成，复用为 AMQP `messageId`） |
| `exchange` | `VARCHAR(128)` | `NOT NULL` | 目标 RabbitMQ 交换机 |
| `routing_key` | `VARCHAR(128)` | `NOT NULL` | 目标路由键 |
| `event_type` | `VARCHAR(128)` | `NOT NULL` | 事件类型标识（如 `VIDEO_TRANSCODE_FINISHED`） |
| `payload` | `JSONB` | `NOT NULL` | JSON 事件载荷 |
| `request_id` | `VARCHAR(64)` | — | 写入时捕获的链路追踪 `X-Request-Id` |
| `status` | `VARCHAR(16)` | `NOT NULL, DEFAULT 'PENDING'` | 投递状态：`PENDING`=待投递（失败时按指数退避封顶重试并结合租约 CAS 围栏自愈，超告警阈值记 `ERROR` 日志），`SENT`=已确认投递 |
| `retry_count` | `INTEGER` | `NOT NULL, DEFAULT 0` | 累计重试次数 |
| `next_retry_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 下次允许投递或短事务租约到期时间（UTC） |
| `last_error` | `VARCHAR(500)` | — | 最近一次投递失败摘要 |
| `sent_at` | `TIMESTAMPTZ` | — | Broker Publisher Confirm 确认时间（UTC） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `idx_outbox_events_pending_due` | 部分索引 | `(next_retry_at ASC, id ASC) WHERE status = 'PENDING'` | 专供 `OutboxRelay` 使用 `FOR UPDATE SKIP LOCKED` 按到期时间顺序批量抢占待投递事件 |
| `idx_outbox_events_sent_cleanup` | 部分索引 | `(sent_at ASC) WHERE status = 'SENT'` | 专供定时清理任务按确认时间分批物理回收超过保留期的历史已发事件 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| 异步事件投递（无外键） | RabbitMQ `yozora.file.events` | `exchange`, `routing_key` | 中继按 Broker Confirm 确认后标 `SENT`，由下游 `yozora-anime` 幂等消费 |

**建表 SQL**

```sql
CREATE TABLE outbox_events (
    id BIGINT PRIMARY KEY,
    exchange VARCHAR(128) NOT NULL,
    routing_key VARCHAR(128) NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    payload JSONB NOT NULL,
    request_id VARCHAR(64),
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    retry_count INTEGER NOT NULL DEFAULT 0,
    next_retry_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_error VARCHAR(500),
    sent_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_outbox_events_pending_due ON outbox_events (next_retry_at ASC, id ASC)
WHERE status = 'PENDING';

CREATE INDEX idx_outbox_events_sent_cleanup ON outbox_events (sent_at ASC)
WHERE status = 'SENT';

COMMENT ON TABLE outbox_events IS '通用事务发件箱事件表';
COMMENT ON COLUMN outbox_events.id IS '主键 ID (雪花算法, 复用为 AMQP messageId)';
COMMENT ON COLUMN outbox_events.exchange IS '目标 RabbitMQ 交换机';
COMMENT ON COLUMN outbox_events.routing_key IS '目标路由键';
COMMENT ON COLUMN outbox_events.event_type IS '事件类型标识';
COMMENT ON COLUMN outbox_events.payload IS 'JSON 事件载荷';
COMMENT ON COLUMN outbox_events.request_id IS '链路追踪请求 ID';
COMMENT ON COLUMN outbox_events.status IS '投递状态';
COMMENT ON COLUMN outbox_events.retry_count IS '累计重试次数';
COMMENT ON COLUMN outbox_events.next_retry_at IS '下次允许投递或租约到期时间 (UTC)';
COMMENT ON COLUMN outbox_events.last_error IS '最近一次投递失败摘要';
COMMENT ON COLUMN outbox_events.sent_at IS 'Broker 确认投递时间 (UTC)';
COMMENT ON COLUMN outbox_events.created_at IS '创建时间 (UTC)';
```
