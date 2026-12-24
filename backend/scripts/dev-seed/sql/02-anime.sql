-- 开发环境可重置演示数据：yozora_anime（分类、标签、多状态番剧、周放送日历、分集与外源映射）
-- 调用方需通过 psql -v keep_files=false（或 true）传入是否保留现有文件资产与公开桶 HLS 目录。

BEGIN;

-- 重置前在同事务内采集全部合法旧 HLS 目录前缀（含尚未投递的待清理 Outbox 前缀），避免清空后公开桶残留孤儿 HLS
CREATE TEMP TABLE _dev_reset_old_hls_prefixes ON COMMIT DROP AS
SELECT DISTINCT prefix
FROM (
    SELECT output_prefix AS prefix
    FROM episode_videos
    WHERE output_prefix ~ '^hls/[A-Za-z0-9/_-]+/$'
      AND output_prefix NOT LIKE '%..%'
    UNION
    SELECT elem AS prefix
    FROM outbox_events,
         LATERAL jsonb_array_elements_text(COALESCE(payload->'publicPrefixes', '[]'::jsonb)) AS elem
    WHERE event_type = 'MEDIA_CLEANUP_REQUESTED'
      AND status = 'PENDING'
      AND elem ~ '^hls/[A-Za-z0-9/_-]+/$'
      AND elem NOT LIKE '%..%'
) t;

TRUNCATE TABLE
    outbox_events,
    episode_external_mappings,
    anime_external_mappings,
    episode_videos,
    episodes,
    anime_tags,
    animes,
    tags,
    categories;

INSERT INTO categories (id, code, name, sort_order, status, created_at, updated_at) VALUES
    (900000000000002001, 'tv', 'TV 动画', 10, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days'),
    (900000000000002002, 'movie', '剧场版', 20, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days'),
    (900000000000002003, 'ova', 'OVA / OAD', 30, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days'),
    (900000000000002004, 'web', '网络动画', 40, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days');

INSERT INTO tags (id, name, featured, sort_order, status, created_at, updated_at) VALUES
    (900000000000002101, '奇幻', TRUE, 10, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days'),
    (900000000000002102, '科幻', TRUE, 20, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days'),
    (900000000000002103, '日常', TRUE, 30, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days'),
    (900000000000002104, '治愈', TRUE, 40, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days'),
    (900000000000002105, '悬疑', FALSE, 50, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days'),
    (900000000000002106, '热血', TRUE, 60, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days'),
    (900000000000002107, '校园', FALSE, 70, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days'),
    (900000000000002108, '音乐', FALSE, 80, 'ENABLED', CURRENT_TIMESTAMP - INTERVAL '30 days', CURRENT_TIMESTAMP - INTERVAL '30 days');

INSERT INTO animes (
    id, title, original_title, aliases, summary, category_id,
    cover_file_id, cover_object_key, banner_file_id, banner_object_key,
    studio, region, release_date, release_year, release_season, broadcast_weekday,
    total_episodes, broadcast_status, publish_status, deleted_at, created_at, updated_at
) VALUES
    (900000000000003001, '星夜巡航记', 'Hoshizora Cruise', '["夜空巡航", "Starlight Cruise"]'::jsonb,
     '在轨道列车穿梭星海的时代，见习观测员与同伴沿途记录濒临消逝的微光星域。', 900000000000002001,
     NULL, NULL, NULL, NULL,
     'CloverWorks', 'JAPAN', DATE '2026-10-05', 2026, 'AUTUMN', 'MONDAY',
     12, 'AIRING', 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '14 days', CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (900000000000003002, '苍蓝回声乐团', 'Azure Echoes', '["苍蓝回声"]'::jsonb,
     '海滨高中的轻音部少女们在毕业季前筹备最后的夏日港湾演出。', 900000000000002001,
     NULL, NULL, NULL, NULL,
     'Kyoto Animation', 'JAPAN', DATE '2026-10-09', 2026, 'AUTUMN', 'FRIDAY',
     12, 'AIRING', 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '12 days', CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (900000000000003003, '零时迷宫档案', 'Zero Hour Labyrinth', '["零时迷宫"]'::jsonb,
     '城市每晚零点出现十分钟的镜像街道，案件调查员在时间缝隙中拼凑真相。', 900000000000002001,
     NULL, NULL, NULL, NULL,
     'Wit Studio', 'JAPAN', DATE '2026-10-11', 2026, 'AUTUMN', 'SUNDAY',
     24, 'AIRING', 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '11 days', CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (900000000000003004, '白银边境物语', 'Silver Frontier', '["白银边境"]'::jsonb,
     '跨越雪原古道的护卫小队揭开失落历法与古代遗迹的秘密。', 900000000000002001,
     NULL, NULL, NULL, NULL,
     'Madhouse', 'JAPAN', DATE '2025-04-06', 2025, 'SPRING', NULL,
     24, 'FINISHED', 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '20 days', CURRENT_TIMESTAMP - INTERVAL '5 days'),
    (900000000000003005, '云海灯塔：剧场版', 'Cloudsea Lighthouse Movie', '["云海灯塔"]'::jsonb,
     '守塔少年与迷航飞艇少女在积雨云之上重逢的治愈长篇剧场版。', 900000000000002002,
     NULL, NULL, NULL, NULL,
     'CoMix Wave Films', 'JAPAN', DATE '2025-07-18', 2025, 'SUMMER', NULL,
     1, 'FINISHED', 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '18 days', CURRENT_TIMESTAMP - INTERVAL '4 days'),
    (900000000000003006, '青岚剑录', 'Qinglan Chronicles', '["青岚录"]'::jsonb,
     '山城少年踏上江湖历练之旅，守护古镇秘典的新番预告作品。', 900000000000002004,
     NULL, NULL, NULL, NULL,
     'Studio Lan', 'CHINA', DATE '2027-01-10', 2027, 'WINTER', NULL,
     16, 'UPCOMING', 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '7 days', CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (900000000000003007, '未公开草稿企划', 'Draft Project Alpha', '[]'::jsonb,
     '用于管理端草稿编辑与上架流程测试的演示条目。', 900000000000002003,
     NULL, NULL, NULL, NULL,
     'Yozora Studio', 'JAPAN', DATE '2026-11-01', 2026, 'AUTUMN', NULL,
     6, 'UPCOMING', 'DRAFT', NULL, CURRENT_TIMESTAMP - INTERVAL '3 days', CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (900000000000003008, '已下架归档番剧', 'Offline Archive Demo', '[]'::jsonb,
     '用于管理端下架状态及用户收藏不可用态演示。', 900000000000002001,
     NULL, NULL, NULL, NULL,
     'Archive Works', 'OTHER', DATE '2024-01-12', 2024, 'WINTER', NULL,
     12, 'FINISHED', 'OFFLINE', NULL, CURRENT_TIMESTAMP - INTERVAL '25 days', CURRENT_TIMESTAMP - INTERVAL '3 days');

INSERT INTO anime_tags (anime_id, tag_id, created_at) VALUES
    (900000000000003001, 900000000000002101, CURRENT_TIMESTAMP - INTERVAL '14 days'),
    (900000000000003001, 900000000000002102, CURRENT_TIMESTAMP - INTERVAL '14 days'),
    (900000000000003001, 900000000000002104, CURRENT_TIMESTAMP - INTERVAL '14 days'),
    (900000000000003002, 900000000000002103, CURRENT_TIMESTAMP - INTERVAL '12 days'),
    (900000000000003002, 900000000000002107, CURRENT_TIMESTAMP - INTERVAL '12 days'),
    (900000000000003002, 900000000000002108, CURRENT_TIMESTAMP - INTERVAL '12 days'),
    (900000000000003003, 900000000000002102, CURRENT_TIMESTAMP - INTERVAL '11 days'),
    (900000000000003003, 900000000000002105, CURRENT_TIMESTAMP - INTERVAL '11 days'),
    (900000000000003004, 900000000000002101, CURRENT_TIMESTAMP - INTERVAL '20 days'),
    (900000000000003004, 900000000000002106, CURRENT_TIMESTAMP - INTERVAL '20 days'),
    (900000000000003005, 900000000000002101, CURRENT_TIMESTAMP - INTERVAL '18 days'),
    (900000000000003005, 900000000000002104, CURRENT_TIMESTAMP - INTERVAL '18 days'),
    (900000000000003006, 900000000000002106, CURRENT_TIMESTAMP - INTERVAL '7 days');

INSERT INTO episodes (
    id, anime_id, episode_type, episode_number, title, original_title, summary,
    air_date, active_video_id, sort_order, publish_status, deleted_at, created_at, updated_at
) VALUES
    (900000000000004001, 900000000000003001, 'MAIN', '1', '启程的星轨站台', 'Departure Platform', '见习观测员首次登上夜间星海列车。',
     DATE '2026-10-05', NULL, 10, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '14 days', CURRENT_TIMESTAMP - INTERVAL '14 days'),
    (900000000000004002, 900000000000003001, 'MAIN', '2', '微光星云的信标', 'Nebula Beacon', '列车在漂流灯塔旁收到来自十年前的无线电讯号。',
     DATE '2026-10-12', NULL, 20, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '10 days', CURRENT_TIMESTAMP - INTERVAL '10 days'),
    (900000000000004003, 900000000000003001, 'MAIN', '3', '无风之海的停靠', 'Calm Sea Stop', '全员在低重力港湾补给并修复星图仪。',
     DATE '2026-10-19', NULL, 30, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '5 days', CURRENT_TIMESTAMP - INTERVAL '5 days'),
    (900000000000004004, 900000000000003001, 'SP', 'SP1', '车厢幕后访谈', 'Special Behind', '制作组与声优特别篇。',
     DATE '2026-10-22', NULL, 90010, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '3 days', CURRENT_TIMESTAMP - INTERVAL '3 days'),
    (900000000000004005, 900000000000003001, 'PV', 'PV1', '先导预告片', 'Teaser PV', '正式放送前先导 PV。',
     DATE '2026-09-20', NULL, 95010, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '15 days', CURRENT_TIMESTAMP - INTERVAL '15 days'),
    (900000000000004006, 900000000000003002, 'MAIN', '1', '海风与第一段和弦', 'Sea Breeze Chord', '轻音部在旧活动室重新拾起尘封的贝斯。',
     DATE '2026-10-09', NULL, 10, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '12 days', CURRENT_TIMESTAMP - INTERVAL '12 days'),
    (900000000000004007, 900000000000003002, 'MAIN', '2', '黄昏练习曲', 'Sunset Etude', '为港湾音乐节创作全新主打曲。',
     DATE '2026-10-16', NULL, 20, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '6 days', CURRENT_TIMESTAMP - INTERVAL '6 days'),
    (900000000000004008, 900000000000003003, 'MAIN', '1', '零点零一分的钟楼', 'Clocktower 00:01', '调查员首次踏入镜像街道并发现失踪案线索。',
     DATE '2026-10-11', NULL, 10, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '11 days', CURRENT_TIMESTAMP - INTERVAL '11 days'),
    (900000000000004009, 900000000000003003, 'MAIN', '2', '双面回廊', 'Twin Corridor', '第二起时钟停摆事件揭开幕后组织轮廓。',
     DATE '2026-10-18', NULL, 20, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '4 days', CURRENT_TIMESTAMP - INTERVAL '4 days'),
    (900000000000004010, 900000000000003004, 'MAIN', '1', '雪原出发', 'Snowfield Departure', '护卫小队从边境要塞起程。',
     DATE '2025-04-06', NULL, 10, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '20 days', CURRENT_TIMESTAMP - INTERVAL '20 days'),
    (900000000000004011, 900000000000003004, 'MAIN', '24', '白银历的终章', 'Finale of Silver', '跨越千年的星历真相终于揭晓。',
     DATE '2025-09-21', NULL, 240, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '19 days', CURRENT_TIMESTAMP - INTERVAL '19 days'),
    (900000000000004012, 900000000000003005, 'MAIN', '1', '剧场版正片', 'Full Feature', '完整剧场版正片。',
     DATE '2025-07-18', NULL, 10, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '18 days', CURRENT_TIMESTAMP - INTERVAL '18 days'),
    (900000000000004013, 900000000000003007, 'MAIN', '1', '草稿第一集', 'Draft Ep 1', '待审核草稿分集。',
     NULL, NULL, 10, 'DRAFT', NULL, CURRENT_TIMESTAMP - INTERVAL '2 days', CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (900000000000004014, 900000000000003008, 'MAIN', '1', '归档第一集', 'Offline Ep 1', '已下架番剧下的分集样本。',
     DATE '2024-01-12', NULL, 10, 'PUBLISHED', NULL, CURRENT_TIMESTAMP - INTERVAL '25 days', CURRENT_TIMESTAMP - INTERVAL '25 days');

INSERT INTO anime_external_mappings (
    id, anime_id, source, external_id, external_url, auto_sync_enabled,
    last_sync_status, last_sync_error, last_synced_at, created_at, updated_at
) VALUES
    (900000000000005001, 900000000000003001, 'BANGUMI', '990001', 'https://bgm.tv/subject/990001', FALSE,
     'SUCCEEDED', NULL, CURRENT_TIMESTAMP - INTERVAL '6 hours', CURRENT_TIMESTAMP - INTERVAL '14 days', CURRENT_TIMESTAMP - INTERVAL '6 hours'),
    (900000000000005002, 900000000000003003, 'BANGUMI', '990003', 'https://bgm.tv/subject/990003', FALSE,
     'FAILED', '模拟演示：外部数据源临时响应超时', CURRENT_TIMESTAMP - INTERVAL '3 hours', CURRENT_TIMESTAMP - INTERVAL '11 days', CURRENT_TIMESTAMP - INTERVAL '3 hours');

-- 若未启用 --keep-files 且存在旧 HLS 目录，在同一事务内写入清理 Outbox 事件，待服务启动后自动回收
INSERT INTO outbox_events (
    id, exchange, routing_key, event_type, payload, status, retry_count, next_retry_at, created_at
)
SELECT
    900000000000099001,
    'yozora.file.work',
    'file.work.media-cleanup',
    'MEDIA_CLEANUP_REQUESTED',
    jsonb_build_object(
        'fileIds', '[]'::jsonb,
        'publicPrefixes', jsonb_agg(prefix ORDER BY prefix)
    ),
    'PENDING',
    0,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
FROM _dev_reset_old_hls_prefixes
WHERE NOT (:keep_files::boolean)
HAVING COUNT(*) > 0;

COMMIT;
