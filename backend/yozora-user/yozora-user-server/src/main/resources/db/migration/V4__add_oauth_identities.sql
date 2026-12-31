-- 新增第三方 OAuth 2.0 账号身份关联表（仅面向 C 端普通用户）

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
