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
| `username` | `VARCHAR(64)` | `NOT NULL` | 登录用户名（注册业务校验上限 40，库层放宽至 64 兜底） |
| `nickname` | `VARCHAR(64)` | `NOT NULL` | 展示昵称（注册业务校验上限 48，缺省取用户名） |
| `avatar_file_id` | `BIGINT` | — | 头像文件资产 ID（逻辑关联 `yozora-file`，可空） |
| `avatar_object_key` | `VARCHAR(512)` | — | 头像对象相对路径（可空，对外返回时由 `FileUrlResolver` 拼接公开前缀） |
| `password_hash` | `VARCHAR(255)` | `NOT NULL` | 带算法前缀的密码哈希（`DelegatingPasswordEncoder`，默认 `{bcrypt}`） |
| `role` | `VARCHAR(32)` | `NOT NULL` | 角色编码：`USER`=普通用户，`ADMIN`=普通管理员，`SUPER_ADMIN`=超级管理员 |
| `status` | `VARCHAR(32)` | `NOT NULL` | 账号状态：`ACTIVE`=正常，`BANNED`=封禁，`DISABLED`=停用 |
| `last_login_at` | `TIMESTAMPTZ` | — | 最近登录时间（UTC） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_user_accounts_type_username` | 唯一约束 | `(account_type, username)` | 登录按端与用户名精准查询 + 保证同端用户名唯一 |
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
    nickname VARCHAR(64) NOT NULL,
    avatar_file_id BIGINT,
    avatar_object_key VARCHAR(512),
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    last_login_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_user_accounts_type_username UNIQUE (account_type, username)
);
CREATE INDEX idx_user_accounts_type_status_created ON user_accounts (account_type, status, created_at DESC);
COMMENT ON TABLE user_accounts IS '统一账号表';
COMMENT ON COLUMN user_accounts.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN user_accounts.account_type IS '账号类型';
COMMENT ON COLUMN user_accounts.username IS '登录用户名';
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
