# 用户与认证服务数据库设计（`yozora_user`）

本文档归档 `yozora-user` 服务在独立逻辑库 `yozora_user` 下已落地的表结构与索引定义。

---

## user_accounts 表

存储 C 端普通用户与 B 端管理员的统一认证凭证、基础展示信息（昵称与头像）、角色及账号状态。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `account_type` | `VARCHAR(32)` | `NOT NULL` | 账号类型：`USER`=普通用户，`ADMIN`=管理员 |
| `username` | `VARCHAR(64)` | `NOT NULL` | 内部唯一登录用户名（C 端邮箱注册由服务端自动生成，管理员与历史账号支持用户名登录） |
| `email` | `VARCHAR(255)` | — | 绑定邮箱（小写归一化存储，可空；同 `account_type` 下非空唯一） |
| `nickname` | `VARCHAR(64)` | `NOT NULL` | 展示昵称（注册业务校验上限 48，缺省取邮箱前缀） |
| `avatar_file_id` | `BIGINT` | — | 头像文件资产 ID（逻辑关联 `yozora-file`，可空） |
| `avatar_object_key` | `VARCHAR(512)` | — | 头像对象相对路径（可空，对外返回时由 `FileUrlResolver` 拼接公开前缀） |
| `password_hash` | `VARCHAR(255)` | — | 带算法前缀的密码哈希（`DelegatingPasswordEncoder`，默认 `{bcrypt}`；允许为空以兼容后续无密码 OAuth 账号） |
| `role` | `VARCHAR(32)` | `NOT NULL` | 角色编码：`USER`=普通用户，`ADMIN`=普通管理员，`SUPER_ADMIN`=超级管理员 |
| `status` | `VARCHAR(32)` | `NOT NULL` | 账号状态：`ACTIVE`=正常，`BANNED`=封禁，`DISABLED`=停用 |
| `last_login_at` | `TIMESTAMPTZ` | — | 最近登录时间（UTC） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_user_accounts_type_username` | 唯一约束 | `(account_type, username)` | 按端与用户名精准查询 + 保证同端用户名唯一 |
| `uk_user_accounts_type_email` | 部分唯一索引 | `(account_type, email) WHERE email IS NOT NULL` | 邮箱注册/登录/找回密码与换绑精准查重 + 保证同端非空邮箱唯一 |
| `idx_user_accounts_type_status_created` | 普通索引 | `(account_type, status, created_at DESC)` | 支撑管理端按账号类型与状态分页列表按创建时间倒序展示 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| 1:1（无外键） | `user_profiles` | `user_profiles.user_id = user_accounts.id` | 仅 C 端普通用户建立资料扩展行，管理员不建资料行 |
| 1:N（无外键） | `auth_sessions` | `auth_sessions.account_id = user_accounts.id` | 一个账号可同时存在多个设备的活跃登录会话 |
| 逻辑引用（无外键） | `yozora_file.file_objects` | `avatar_file_id` | 跨库不建物理外键，更新头像时经 `yozora-file-api` 校验归属与可用性 |

**建表 SQL**

```sql
CREATE TABLE user_accounts (
    id BIGINT PRIMARY KEY,
    account_type VARCHAR(32) NOT NULL,
    username VARCHAR(64) NOT NULL,
    email VARCHAR(255),
    nickname VARCHAR(64) NOT NULL,
    avatar_file_id BIGINT,
    avatar_object_key VARCHAR(512),
    password_hash VARCHAR(255),
    role VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    last_login_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_user_accounts_type_username UNIQUE (account_type, username)
);
CREATE UNIQUE INDEX uk_user_accounts_type_email ON user_accounts (account_type, email) WHERE email IS NOT NULL;
CREATE INDEX idx_user_accounts_type_status_created ON user_accounts (account_type, status, created_at DESC);
COMMENT ON TABLE user_accounts IS '统一账号表';
COMMENT ON COLUMN user_accounts.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN user_accounts.account_type IS '账号类型';
COMMENT ON COLUMN user_accounts.username IS '登录用户名';
COMMENT ON COLUMN user_accounts.email IS '绑定邮箱 (小写归一化)';
COMMENT ON COLUMN user_accounts.nickname IS '展示昵称';
COMMENT ON COLUMN user_accounts.avatar_file_id IS '头像文件 ID';
COMMENT ON COLUMN user_accounts.avatar_object_key IS '头像对象相对路径';
COMMENT ON COLUMN user_accounts.password_hash IS '密码哈希';
COMMENT ON COLUMN user_accounts.role IS '角色';
COMMENT ON COLUMN user_accounts.status IS '账号状态';
COMMENT ON COLUMN user_accounts.last_login_at IS '最近登录时间 (UTC)';
COMMENT ON COLUMN user_accounts.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN user_accounts.updated_at IS '更新时间 (UTC)';
```

---

## user_profiles 表

存储仅面向 C 端用户的 1:1 个性化扩展资料（与 `user_accounts.id` 共享主键，管理员不建行）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `user_id` | `BIGINT` | `PK` | 用户账号 ID（与 `user_accounts.id` 1:1 共享主键） |
| `bio` | `VARCHAR(512)` | — | 个人简介（可空） |
| `gender` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'UNKNOWN'` | 性别：`UNKNOWN`=未知，`MALE`=男，`FEMALE`=女，`OTHER`=其他 |
| `birthday` | `DATE` | — | 生日（可空） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `user_profiles_pkey` | 主键索引 | `(user_id)` | 单查与批量按 `user_id` 查询均直接命中主键索引，无需额外二级索引 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| 1:1（无外键） | `user_accounts` | `user_id = user_accounts.id` | C 端用户注册时在同一本地事务中同步初始化 |

**建表 SQL**

```sql
CREATE TABLE user_profiles (
    user_id BIGINT PRIMARY KEY,
    bio VARCHAR(512),
    gender VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    birthday DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE user_profiles IS '用户资料表';
COMMENT ON COLUMN user_profiles.user_id IS '用户账号 ID';
COMMENT ON COLUMN user_profiles.bio IS '个人简介';
COMMENT ON COLUMN user_profiles.gender IS '性别';
COMMENT ON COLUMN user_profiles.birthday IS '生日';
COMMENT ON COLUMN user_profiles.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN user_profiles.updated_at IS '更新时间 (UTC)';
```

---

## auth_sessions 表

存储 C/B 双端持久化登录会话，不存明文令牌，仅记录当前有效刷新令牌的 `refresh_jti` 用于防重放检测与 CAS 轮转。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 会话主键 ID（应用层雪花算法生成，对应 JWT 的 `sid` 声明） |
| `account_id` | `BIGINT` | `NOT NULL` | 所属账号 ID |
| `account_type` | `VARCHAR(32)` | `NOT NULL` | 账号类型：`USER`=普通用户，`ADMIN`=管理员 |
| `refresh_jti` | `VARCHAR(64)` | `NOT NULL` | 当前有效刷新令牌的唯一标识（JWT `jti`），每次刷新原子轮转 |
| `user_agent` | `VARCHAR(512)` | — | 登录客户端 User-Agent（超长自动截断至 512 字符） |
| `ip_address` | `VARCHAR(64)` | — | 登录客户端 IP 地址 |
| `expires_at` | `TIMESTAMPTZ` | `NOT NULL` | 会话与刷新令牌过期时间（UTC） |
| `revoked_at` | `TIMESTAMPTZ` | — | 吊销时间（UTC，为 `NULL` 表示未吊销） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_auth_sessions_refresh_jti` | 唯一约束 | `(refresh_jti)` | 保证每次签发与轮转的刷新令牌 `jti` 全局唯一 |
| `idx_auth_sessions_account_active` | 部分索引 | `(account_id, account_type, created_at DESC) WHERE revoked_at IS NULL` | 专供查询账号活跃会话列表及封禁/改密全量吊销活跃会话 |
| `idx_auth_sessions_expires_at` | 普通索引 | `(expires_at)` | 支撑后续定期扫描清理过期历史会话 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（无外键） | `user_accounts` | `account_id`, `account_type` | 归属账号与端隔离校验 |

**建表 SQL**

```sql
CREATE TABLE auth_sessions (
    id BIGINT PRIMARY KEY,
    account_id BIGINT NOT NULL,
    account_type VARCHAR(32) NOT NULL,
    refresh_jti VARCHAR(64) NOT NULL,
    user_agent VARCHAR(512),
    ip_address VARCHAR(64),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_auth_sessions_refresh_jti UNIQUE (refresh_jti)
);
CREATE INDEX idx_auth_sessions_account_active ON auth_sessions (account_id, account_type, created_at DESC)
WHERE revoked_at IS NULL;
CREATE INDEX idx_auth_sessions_expires_at ON auth_sessions (expires_at);
COMMENT ON TABLE auth_sessions IS '认证会话表';
COMMENT ON COLUMN auth_sessions.id IS '会话主键 ID (雪花算法)';
COMMENT ON COLUMN auth_sessions.account_id IS '所属账号 ID';
COMMENT ON COLUMN auth_sessions.account_type IS '账号类型';
COMMENT ON COLUMN auth_sessions.refresh_jti IS '刷新令牌唯一标识 (jti)';
COMMENT ON COLUMN auth_sessions.user_agent IS '客户端 User-Agent';
COMMENT ON COLUMN auth_sessions.ip_address IS '客户端 IP 地址';
COMMENT ON COLUMN auth_sessions.expires_at IS '过期时间 (UTC)';
COMMENT ON COLUMN auth_sessions.revoked_at IS '吊销时间 (UTC)';
COMMENT ON COLUMN auth_sessions.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN auth_sessions.updated_at IS '更新时间 (UTC)';
```

---

## user_oauth_identities 表

存储 C 端普通用户绑定的第三方 OAuth 2.0 身份关联（不存储外部 `access_token` / `refresh_token`）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `user_id` | `BIGINT` | `NOT NULL` | 关联普通用户 ID（逻辑关联 `user_accounts.id`） |
| `provider` | `VARCHAR(32)` | `NOT NULL` | 第三方平台编码：`GITHUB` / `GOOGLE` |
| `provider_user_id` | `VARCHAR(128)` | `NOT NULL` | 第三方平台唯一用户标识（GitHub 数字 `id` 字符串 / Google OIDC `sub`） |
| `provider_username` | `VARCHAR(128)` | — | 第三方平台展示账号名（可空） |
| `provider_email` | `VARCHAR(255)` | — | 绑定或登录时的已验证邮箱快照（可空） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_user_oauth_provider_uid` | 唯一约束 | `(provider, provider_user_id)` | OAuth 回调换票登录精准定位绑定用户 + 保证同一第三方账号仅可绑定一个站内账号 |
| `uk_user_oauth_user_provider` | 唯一约束 | `(user_id, provider)` | 查询单用户绑定列表/校验平台重复绑定 + 保证同一用户同平台最多绑定一个账号 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（无外键） | `user_accounts` | `user_oauth_identities.user_id = user_accounts.id` | 仅面向 C 端普通用户，一账号可绑定多个不同第三方平台 |

**建表 SQL**

```sql
CREATE TABLE user_oauth_identities (
    id BIGINT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    provider VARCHAR(32) NOT NULL,
    provider_user_id VARCHAR(128) NOT NULL,
    provider_username VARCHAR(128),
    provider_email VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_user_oauth_provider_uid UNIQUE (provider, provider_user_id),
    CONSTRAINT uk_user_oauth_user_provider UNIQUE (user_id, provider)
);
COMMENT ON TABLE user_oauth_identities IS '用户第三方 OAuth 账号绑定表';
COMMENT ON COLUMN user_oauth_identities.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN user_oauth_identities.user_id IS '关联普通用户 ID';
COMMENT ON COLUMN user_oauth_identities.provider IS '第三方平台编码';
COMMENT ON COLUMN user_oauth_identities.provider_user_id IS '第三方平台唯一用户标识';
COMMENT ON COLUMN user_oauth_identities.provider_username IS '第三方平台展示账号名';
COMMENT ON COLUMN user_oauth_identities.provider_email IS '绑定或登录时的已验证邮箱快照';
COMMENT ON COLUMN user_oauth_identities.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN user_oauth_identities.updated_at IS '更新时间 (UTC)';
```

---

## outbox_events 表

通用事务发件箱事件表（由 `yozora-common-outbox` 统一读写与中继），保证 `yozora-user` 在替换或移除用户头像时与通知 `yozora-file` 清理旧头像的原子一致性。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成，复用为 AMQP `messageId`） |
| `exchange` | `VARCHAR(128)` | `NOT NULL` | 目标 RabbitMQ 交换机 |
| `routing_key` | `VARCHAR(128)` | `NOT NULL` | 目标路由键 |
| `event_type` | `VARCHAR(128)` | `NOT NULL` | 事件类型标识（如 `MEDIA_CLEANUP_REQUESTED`） |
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
| 异步事件投递（无外键） | RabbitMQ `yozora.file.work` | `exchange`, `routing_key` | 中继按 Broker Confirm 确认后标 `SENT`，由 `yozora-file` 无状态消费清理旧头像 |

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
