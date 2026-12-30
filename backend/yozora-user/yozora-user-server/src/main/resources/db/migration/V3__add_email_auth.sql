-- 扩展统一账号表以支持邮箱认证与无密码账号（兼容后续 OAuth）

ALTER TABLE user_accounts
    ADD COLUMN email VARCHAR(255),
    ALTER COLUMN password_hash DROP NOT NULL;

CREATE UNIQUE INDEX uk_user_accounts_type_email
    ON user_accounts (account_type, email)
    WHERE email IS NOT NULL;

COMMENT ON COLUMN user_accounts.email IS '绑定邮箱 (小写归一化)';
