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