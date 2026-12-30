-- 开发环境可重置演示数据：yozora_user（仅重建 USER 端普通测试账号，保留管理员账号）
-- 测试账号统一密码：Demo@123456

BEGIN;

TRUNCATE TABLE outbox_events;

DELETE FROM auth_sessions
WHERE account_type = 'USER';

DELETE FROM user_oauth_identities;

DELETE FROM user_profiles;

DELETE FROM user_accounts
WHERE account_type = 'USER';

INSERT INTO user_accounts (
    id, account_type, username, email, nickname, avatar_file_id, avatar_object_key,
    password_hash, role, status, last_login_at, created_at, updated_at
) VALUES
    (900000000000001001, 'USER', 'demo', 'demo@yozora.dev', '夜空旅人', NULL, NULL,
     '{bcrypt}$2a$10$yizf68HZkg11PgrGVrTbje8YfNS./pjb7Mf0hPAgWR/W4FYtNleF2', 'USER', 'ACTIVE',
     CURRENT_TIMESTAMP - INTERVAL '2 hours', CURRENT_TIMESTAMP - INTERVAL '10 days', CURRENT_TIMESTAMP - INTERVAL '2 hours'),
    (900000000000001002, 'USER', 'hoshino', 'hoshino@yozora.dev', '星野千夏', NULL, NULL,
     '{bcrypt}$2a$10$yizf68HZkg11PgrGVrTbje8YfNS./pjb7Mf0hPAgWR/W4FYtNleF2', 'USER', 'ACTIVE',
     CURRENT_TIMESTAMP - INTERVAL '6 hours', CURRENT_TIMESTAMP - INTERVAL '6 days', CURRENT_TIMESTAMP - INTERVAL '6 hours'),
    (900000000000001003, 'USER', 'akira', 'akira@yozora.dev', '霜月明', NULL, NULL,
     '{bcrypt}$2a$10$yizf68HZkg11PgrGVrTbje8YfNS./pjb7Mf0hPAgWR/W4FYtNleF2', 'USER', 'ACTIVE',
     CURRENT_TIMESTAMP - INTERVAL '1 day', CURRENT_TIMESTAMP - INTERVAL '4 days', CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (900000000000001004, 'USER', 'sora', 'sora@yozora.dev', '苍穹观测员', NULL, NULL,
     '{bcrypt}$2a$10$yizf68HZkg11PgrGVrTbje8YfNS./pjb7Mf0hPAgWR/W4FYtNleF2', 'USER', 'ACTIVE',
     CURRENT_TIMESTAMP - INTERVAL '30 minutes', CURRENT_TIMESTAMP - INTERVAL '1 hour', CURRENT_TIMESTAMP - INTERVAL '30 minutes'),
    (900000000000001005, 'USER', 'banned_user', 'banned@yozora.dev', '违规测试账号', NULL, NULL,
     '{bcrypt}$2a$10$yizf68HZkg11PgrGVrTbje8YfNS./pjb7Mf0hPAgWR/W4FYtNleF2', 'USER', 'BANNED',
     CURRENT_TIMESTAMP - INTERVAL '3 days', CURRENT_TIMESTAMP - INTERVAL '5 days', CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (900000000000001006, 'USER', 'disabled_user', 'disabled@yozora.dev', '停用测试账号', NULL, NULL,
     '{bcrypt}$2a$10$yizf68HZkg11PgrGVrTbje8YfNS./pjb7Mf0hPAgWR/W4FYtNleF2', 'USER', 'DISABLED',
     NULL, CURRENT_TIMESTAMP - INTERVAL '2 days', CURRENT_TIMESTAMP - INTERVAL '1 day');

INSERT INTO user_profiles (user_id, bio, gender, birthday, created_at, updated_at) VALUES
    (900000000000001001, '每季必追原创与奇幻番，欢迎一起讨论剧情。', 'OTHER', DATE '2001-08-15',
     CURRENT_TIMESTAMP - INTERVAL '10 days', CURRENT_TIMESTAMP - INTERVAL '2 hours'),
    (900000000000001002, '日常治愈系与音乐番爱好者。', 'FEMALE', DATE '2002-04-03',
     CURRENT_TIMESTAMP - INTERVAL '6 days', CURRENT_TIMESTAMP - INTERVAL '6 hours'),
    (900000000000001003, '偏爱硬核科幻与悬疑推理作品。', 'MALE', DATE '1999-11-21',
     CURRENT_TIMESTAMP - INTERVAL '4 days', CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (900000000000001004, '刚入坑的新番观测员。', 'UNKNOWN', NULL,
     CURRENT_TIMESTAMP - INTERVAL '1 hour', CURRENT_TIMESTAMP - INTERVAL '30 minutes'),
    (900000000000001005, '用于管理端封禁治理演示。', 'UNKNOWN', NULL,
     CURRENT_TIMESTAMP - INTERVAL '5 days', CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (900000000000001006, '用于管理端停用状态演示。', 'UNKNOWN', NULL,
     CURRENT_TIMESTAMP - INTERVAL '2 days', CURRENT_TIMESTAMP - INTERVAL '1 day');

COMMIT;
