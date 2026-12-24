# 互动服务数据库设计（`yozora_interaction`）

本文档归档 `yozora-interaction` 服务在独立逻辑库 `yozora_interaction` 下已落地的表结构与索引定义。

---

## anime_stats 表

存储番剧维度的互动聚合统计数据（由 `yozora-interaction` 独占维护，不回写 `yozora-anime` 元数据表）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `anime_id` | `BIGINT` | `PK` | 番剧 ID（逻辑关联 `yozora_anime.animes.id`，上游输入主键） |
| `favorite_count` | `INTEGER` | `NOT NULL, DEFAULT 0, CHECK (favorite_count >= 0)` | 收藏人数（非负约束兜底） |
| `danmaku_count` | `INTEGER` | `NOT NULL, DEFAULT 0, CHECK (danmaku_count >= 0)` | 可见弹幕总数（非负约束兜底） |
| `rating_count` | `INTEGER` | `NOT NULL, DEFAULT 0, CHECK (rating_count >= 0)` | 有效评分人数（仅统计 `NORMAL` 状态评价） |
| `rating_sum` | `BIGINT` | `NOT NULL, DEFAULT 0, CHECK (rating_sum >= 0)` | 有效评分总和（与 `rating_count` 配合计算均分） |
| `comment_count` | `INTEGER` | `NOT NULL, DEFAULT 0, CHECK (comment_count >= 0)` | 可见主楼评论总数（仅统计 `root_id IS NULL` 且 `NORMAL` 主楼） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `anime_stats_pkey` | 主键 | `(anime_id)` | 支撑番剧详情页互动概览按 `anime_id` 单点查询及收藏/弹幕/评分/评论增减时按主键顺序加锁批量原子更新 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| 1:1（跨库逻辑引用） | `yozora-anime` / `animes` | `anime_stats.anime_id` → `animes.id` | 一部番剧最多对应一条统计行，首次发生收藏、发送弹幕、评分或主楼评论时惰性初始化 |

**建表 SQL**

```sql
CREATE TABLE anime_stats (
    anime_id BIGINT PRIMARY KEY,
    favorite_count INTEGER NOT NULL DEFAULT 0,
    danmaku_count INTEGER NOT NULL DEFAULT 0,
    rating_count INTEGER NOT NULL DEFAULT 0,
    rating_sum BIGINT NOT NULL DEFAULT 0,
    comment_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_anime_stats_favorite_count CHECK (favorite_count >= 0),
    CONSTRAINT chk_anime_stats_danmaku_count CHECK (danmaku_count >= 0),
    CONSTRAINT chk_anime_stats_rating_count CHECK (rating_count >= 0),
    CONSTRAINT chk_anime_stats_rating_sum CHECK (rating_sum >= 0),
    CONSTRAINT chk_anime_stats_comment_count CHECK (comment_count >= 0)
);

COMMENT ON TABLE anime_stats IS '番剧互动统计表';
COMMENT ON COLUMN anime_stats.anime_id IS '番剧 ID';
COMMENT ON COLUMN anime_stats.favorite_count IS '收藏人数';
COMMENT ON COLUMN anime_stats.danmaku_count IS '可见弹幕总数';
COMMENT ON COLUMN anime_stats.rating_count IS '有效评分人数';
COMMENT ON COLUMN anime_stats.rating_sum IS '有效评分总和';
COMMENT ON COLUMN anime_stats.comment_count IS '可见主楼评论总数';
COMMENT ON COLUMN anime_stats.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN anime_stats.updated_at IS '更新时间 (UTC)';
```

---

## user_favorites 表

存储普通用户的番剧轻量收藏关系（使用复合主键天然防重）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `user_id` | `BIGINT` | `PK, NOT NULL` | 用户 ID（逻辑关联 `yozora_user.user_accounts.id`） |
| `anime_id` | `BIGINT` | `PK, NOT NULL` | 番剧 ID（逻辑关联 `yozora_anime.animes.id`） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 收藏时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `user_favorites_pkey` | 复合主键 | `(user_id, anime_id)` | 保证同一用户不重复收藏同一部番剧，并支撑详情页判定是否已收藏与取消收藏精准删除 |
| `idx_user_favorites_user_created` | 普通索引 | `(user_id, created_at DESC, anime_id DESC)` | 支撑 C 端「我的收藏」按收藏时间倒序稳定分页查询 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（跨库逻辑引用） | `yozora-user` / `user_accounts` | `user_favorites.user_id` → `user_accounts.id` | 仅普通用户账号可写入收藏记录 |
| N:1（跨库逻辑引用） | `yozora-anime` / `animes` | `user_favorites.anime_id` → `animes.id` | 写入前校验番剧已上架；番剧后续下架或删除时保留记录并标注不可用，允许用户自行取消 |

**建表 SQL**

```sql
CREATE TABLE user_favorites (
    user_id BIGINT NOT NULL,
    anime_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, anime_id)
);

CREATE INDEX idx_user_favorites_user_created ON user_favorites (user_id, created_at DESC, anime_id DESC);

COMMENT ON TABLE user_favorites IS '用户番剧收藏表';
COMMENT ON COLUMN user_favorites.user_id IS '用户 ID';
COMMENT ON COLUMN user_favorites.anime_id IS '番剧 ID';
COMMENT ON COLUMN user_favorites.created_at IS '收藏时间 (UTC)';
```

---

## episode_progresses 表

存储普通用户在每部番剧下各分集的播放进度快照与粘性已看完标记（与 `watch_histories` 解耦，清理观看历史时不删除本表记录）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `user_id` | `BIGINT` | `PK, NOT NULL` | 用户 ID（逻辑关联 `yozora_user.user_accounts.id`） |
| `episode_id` | `BIGINT` | `PK, NOT NULL` | 分集 ID（逻辑关联 `yozora_anime.episodes.id`） |
| `anime_id` | `BIGINT` | `NOT NULL` | 所属番剧 ID（逻辑关联 `yozora_anime.animes.id`，由服务端权威写入） |
| `progress_seconds` | `INTEGER` | `NOT NULL, DEFAULT 0, CHECK (progress_seconds >= 0)` | 播放进度（秒，超总时长时钳制至 `duration_seconds`） |
| `duration_seconds` | `INTEGER` | `NOT NULL, CHECK (duration_seconds > 0)` | 视频总时长快照（秒，取自 `yozora-anime` 生效视频时长） |
| `completed` | `BOOLEAN` | `NOT NULL, DEFAULT FALSE` | 是否已看完（达阈值后粘性保留，重温不重置为 `false`） |
| `watched_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 最近观看时间（UTC） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `episode_progresses_pkey` | 复合主键 | `(user_id, episode_id)` | 保证同一用户同一分集仅存一条进度记录，支撑断点单集查询与 `ON CONFLICT` 粘性 Upsert |
| `idx_episode_progresses_user_anime` | 普通索引 | `(user_id, anime_id)` | 支撑番剧详情页与播放页一次性拉取用户某部番剧的全部分集进度与已看标记 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（跨库逻辑引用） | `yozora-user` / `user_accounts` | `episode_progresses.user_id` → `user_accounts.id` | 仅普通用户账号可上报与查询分集进度 |
| N:1（跨库逻辑引用） | `yozora-anime` / `episodes` | `episode_progresses.episode_id` → `episodes.id` | 上报前校验分集与所属番剧均已上架且存在就绪视频 |

**建表 SQL**

```sql
CREATE TABLE episode_progresses (
    user_id BIGINT NOT NULL,
    episode_id BIGINT NOT NULL,
    anime_id BIGINT NOT NULL,
    progress_seconds INTEGER NOT NULL DEFAULT 0,
    duration_seconds INTEGER NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    watched_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, episode_id),
    CONSTRAINT chk_episode_progresses_progress CHECK (progress_seconds >= 0),
    CONSTRAINT chk_episode_progresses_duration CHECK (duration_seconds > 0)
);

CREATE INDEX idx_episode_progresses_user_anime ON episode_progresses (user_id, anime_id);

COMMENT ON TABLE episode_progresses IS '用户分集播放进度表';
COMMENT ON COLUMN episode_progresses.user_id IS '用户 ID';
COMMENT ON COLUMN episode_progresses.episode_id IS '分集 ID';
COMMENT ON COLUMN episode_progresses.anime_id IS '所属番剧 ID';
COMMENT ON COLUMN episode_progresses.progress_seconds IS '播放进度 (秒)';
COMMENT ON COLUMN episode_progresses.duration_seconds IS '视频总时长快照 (秒)';
COMMENT ON COLUMN episode_progresses.completed IS '是否已看完';
COMMENT ON COLUMN episode_progresses.watched_at IS '最近观看时间 (UTC)';
COMMENT ON COLUMN episode_progresses.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN episode_progresses.updated_at IS '更新时间 (UTC)';
```

---

## watch_histories 表

存储普通用户按番剧维度的最近观看历史快照（每部番剧仅保留最新一条记录，支持单删、批量删与一键清空）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `user_id` | `BIGINT` | `PK, NOT NULL` | 用户 ID（逻辑关联 `yozora_user.user_accounts.id`） |
| `anime_id` | `BIGINT` | `PK, NOT NULL` | 番剧 ID（逻辑关联 `yozora_anime.animes.id`） |
| `episode_id` | `BIGINT` | `NOT NULL` | 最近观看分集 ID（逻辑关联 `yozora_anime.episodes.id`） |
| `progress_seconds` | `INTEGER` | `NOT NULL, DEFAULT 0, CHECK (progress_seconds >= 0)` | 播放进度（秒） |
| `duration_seconds` | `INTEGER` | `NOT NULL, CHECK (duration_seconds > 0)` | 视频总时长快照（秒） |
| `completed` | `BOOLEAN` | `NOT NULL, DEFAULT FALSE` | 该分集最终完播状态（取自同事务 `episode_progresses` Upsert 返回值） |
| `watched_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 最近观看时间（UTC） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `watch_histories_pkey` | 复合主键 | `(user_id, anime_id)` | 保证同一用户每部番剧仅保留一条最近观看记录，支撑详情页 `lastWatched` 单点查询、Upsert 与删除 |
| `idx_watch_histories_user_watched` | 普通索引 | `(user_id, watched_at DESC, anime_id DESC)` | 支撑 C 端观看历史按最近观看时间倒序稳定分页查询 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（跨库逻辑引用） | `yozora-user` / `user_accounts` | `watch_histories.user_id` → `user_accounts.id` | 仅普通用户账号可查询与清理本人观看历史 |
| N:1（跨库逻辑引用） | `yozora-anime` / `animes`、`episodes` | `anime_id` → `animes.id`、`episode_id` → `episodes.id` | 列表查询批量回填番剧与分集摘要并标注可用性，已下架/已删除条目保留以便用户自行清理 |

**建表 SQL**

```sql
CREATE TABLE watch_histories (
    user_id BIGINT NOT NULL,
    anime_id BIGINT NOT NULL,
    episode_id BIGINT NOT NULL,
    progress_seconds INTEGER NOT NULL DEFAULT 0,
    duration_seconds INTEGER NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    watched_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, anime_id),
    CONSTRAINT chk_watch_histories_progress CHECK (progress_seconds >= 0),
    CONSTRAINT chk_watch_histories_duration CHECK (duration_seconds > 0)
);

CREATE INDEX idx_watch_histories_user_watched ON watch_histories (user_id, watched_at DESC, anime_id DESC);

COMMENT ON TABLE watch_histories IS '用户番剧观看历史表';
COMMENT ON COLUMN watch_histories.user_id IS '用户 ID';
COMMENT ON COLUMN watch_histories.anime_id IS '番剧 ID';
COMMENT ON COLUMN watch_histories.episode_id IS '最近观看分集 ID';
COMMENT ON COLUMN watch_histories.progress_seconds IS '播放进度 (秒)';
COMMENT ON COLUMN watch_histories.duration_seconds IS '视频总时长快照 (秒)';
COMMENT ON COLUMN watch_histories.completed IS '该集是否已看完';
COMMENT ON COLUMN watch_histories.watched_at IS '最近观看时间 (UTC)';
COMMENT ON COLUMN watch_histories.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN watch_histories.updated_at IS '更新时间 (UTC)';
```

---

## danmakus 表

存储分集维度的点播时间轴弹幕记录，使用单列 `status` 表达正常展示、管理端隐藏与逻辑删除三态生命周期。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 弹幕主键 ID（应用层雪花算法生成） |
| `anime_id` | `BIGINT` | `NOT NULL` | 所属番剧 ID（逻辑关联 `yozora_anime.animes.id`，由服务端根据分集摘要权威写入） |
| `episode_id` | `BIGINT` | `NOT NULL` | 所属分集 ID（逻辑关联 `yozora_anime.episodes.id`） |
| `user_id` | `BIGINT` | `NOT NULL` | 发送者用户 ID（逻辑关联 `yozora_user.user_accounts.id`） |
| `time_ms` | `INTEGER` | `NOT NULL, CHECK (time_ms >= 0)` | 弹幕时间点（毫秒，超分集时长时钳制至分集末尾） |
| `mode` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'SCROLL'` | 展示模式：`SCROLL`=滚动，`TOP`=顶部，`BOTTOM`=底部 |
| `color` | `VARCHAR(16)` | `NOT NULL, DEFAULT '#FFFFFF'` | 弹幕颜色十六进制值（规范化为大写 `#RRGGBB`） |
| `content` | `VARCHAR(255)` | `NOT NULL` | 弹幕正文内容（业务上限 100 字符，底层长度放宽兜底） |
| `status` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'NORMAL'` | 治理状态：`NORMAL`=正常可见，`HIDDEN`=管理端隐藏，`DELETED`=逻辑删除 |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC，逻辑删除后即删除时间） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `danmakus_pkey` | 主键 | `(id)` | 支撑单条弹幕查询、用户自删与管理端按主键加锁批量状态变更/逻辑删除 |
| `idx_danmakus_episode_public` | 部分普通索引 | `(episode_id, id DESC) WHERE status = 'NORMAL'` | 支撑 C 端分集拉取最新 N 条正常弹幕后再按时间轴正序返回 |
| `idx_danmakus_manage_created` | 部分普通索引 | `(created_at DESC, id DESC) WHERE status <> 'DELETED'` | 支撑管理端默认按创建时间倒序分页及按发送时间范围筛选未逻辑删除弹幕 |
| `idx_danmakus_manage_episode` | 部分普通索引 | `(episode_id, created_at DESC, id DESC) WHERE status <> 'DELETED'` | 支撑管理端按分集筛选未逻辑删除弹幕并按创建时间倒序分页 |
| `idx_danmakus_manage_anime` | 部分普通索引 | `(anime_id, created_at DESC, id DESC) WHERE status <> 'DELETED'` | 支撑管理端按番剧筛选未逻辑删除弹幕并按创建时间倒序分页 |
| `idx_danmakus_manage_user` | 部分普通索引 | `(user_id, created_at DESC, id DESC) WHERE status <> 'DELETED'` | 支撑管理端按发送者用户追溯历史未逻辑删除弹幕并按创建时间倒序分页 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（跨库逻辑引用） | `yozora-user` / `user_accounts` | `danmakus.user_id` → `user_accounts.id` | 仅普通用户账号可发送与删除本人正常弹幕；管理端检索批量回填用户名与昵称 |
| N:1（跨库逻辑引用） | `yozora-anime` / `animes`、`episodes` | `anime_id` → `animes.id`、`episode_id` → `episodes.id` | 发送前校验分集上架且可播；管理端检索批量回填番剧与分集摘要 |

**建表 SQL**

```sql
CREATE TABLE danmakus (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    episode_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    time_ms INTEGER NOT NULL,
    mode VARCHAR(32) NOT NULL DEFAULT 'SCROLL',
    color VARCHAR(16) NOT NULL DEFAULT '#FFFFFF',
    content VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'NORMAL',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_danmakus_time_ms CHECK (time_ms >= 0)
);

CREATE INDEX idx_danmakus_episode_public
    ON danmakus (episode_id, id DESC)
    WHERE status = 'NORMAL';

CREATE INDEX idx_danmakus_manage_created
    ON danmakus (created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_danmakus_manage_episode
    ON danmakus (episode_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_danmakus_manage_anime
    ON danmakus (anime_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_danmakus_manage_user
    ON danmakus (user_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

COMMENT ON TABLE danmakus IS '分集点播时间轴弹幕表';
COMMENT ON COLUMN danmakus.id IS '弹幕主键 ID';
COMMENT ON COLUMN danmakus.anime_id IS '所属番剧 ID';
COMMENT ON COLUMN danmakus.episode_id IS '所属分集 ID';
COMMENT ON COLUMN danmakus.user_id IS '发送者用户 ID';
COMMENT ON COLUMN danmakus.time_ms IS '弹幕时间点 (毫秒)';
COMMENT ON COLUMN danmakus.mode IS '弹幕展示模式';
COMMENT ON COLUMN danmakus.color IS '弹幕颜色十六进制值';
COMMENT ON COLUMN danmakus.content IS '弹幕正文内容';
COMMENT ON COLUMN danmakus.status IS '弹幕治理状态';
COMMENT ON COLUMN danmakus.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN danmakus.updated_at IS '更新时间 (UTC)';
```

---

## anime_reviews 表

存储普通用户对番剧的评分与可选短评记录（单表合一，每人每部番剧最多保留一条未删除记录）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 评价主键 ID（应用层雪花算法生成） |
| `anime_id` | `BIGINT` | `NOT NULL` | 所属番剧 ID（逻辑关联 `yozora_anime.animes.id`） |
| `user_id` | `BIGINT` | `NOT NULL` | 评价用户 ID（逻辑关联 `yozora_user.user_accounts.id`） |
| `score` | `SMALLINT` | `NOT NULL, CHECK (score BETWEEN 1 AND 10)` | 番剧评分（1~10 整数分） |
| `content` | `VARCHAR(1024)` | — | 短评正文内容（纯打分时为 `NULL`，业务上限 500 字符） |
| `like_count` | `INTEGER` | `NOT NULL, DEFAULT 0, CHECK (like_count >= 0)` | 点赞总数（非负约束兜底，与 `content_likes` 同事务维护） |
| `status` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'NORMAL'` | 治理状态：`NORMAL`=正常可见，`BLOCKED`=管理员屏蔽，`DELETED`=逻辑删除 |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC，点赞不刷新该时间） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `anime_reviews_pkey` | 主键 | `(id)` | 支撑单条评价查询、点赞校验及管理端按主键顺序加锁批量状态变更/逻辑删除 |
| `uk_anime_reviews_user_anime` | 部分唯一索引 | `(user_id, anime_id) WHERE status <> 'DELETED'` | 保证每人每部番剧最多保留一条未删除评价，并支撑详情页 `myReview` 与 `PUT` 幂等加锁查询 |
| `idx_anime_reviews_anime_hot` | 部分普通索引 | `(anime_id, like_count DESC, created_at DESC, id DESC) WHERE status = 'NORMAL' AND content IS NOT NULL` | 支撑 C 端番剧公开短评默认按热门（点赞数）倒序分页 |
| `idx_anime_reviews_anime_latest` | 部分普通索引 | `(anime_id, created_at DESC, id DESC) WHERE status = 'NORMAL' AND content IS NOT NULL` | 支撑 C 端番剧公开短评按最新发布时间倒序分页 |
| `idx_anime_reviews_anime_score` | 部分普通索引 | `(anime_id, score DESC, created_at DESC, id DESC) WHERE status = 'NORMAL' AND content IS NOT NULL` | 支撑 C 端番剧公开短评按高分/低分正反向扫描分页 |
| `idx_anime_reviews_user_updated` | 部分普通索引 | `(user_id, updated_at DESC, id DESC) WHERE status <> 'DELETED'` | 支撑 C 端个人中心「我的评价」按最近更新时间倒序分页 |
| `idx_anime_reviews_manage_created` | 部分普通索引 | `(created_at DESC, id DESC) WHERE status <> 'DELETED'` | 支撑管理端评价列表默认倒序分页与发送时间范围筛选 |
| `idx_anime_reviews_manage_anime` | 部分普通索引 | `(anime_id, created_at DESC, id DESC) WHERE status <> 'DELETED'` | 支撑管理端按番剧维度筛选评价并按创建时间倒序分页 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（跨库逻辑引用） | `yozora-user` / `user_accounts` | `anime_reviews.user_id` → `user_accounts.id` | 仅普通用户可发表、编辑或删除本人评价；C 端回填作者昵称头像，管理端回填用户名与昵称 |
| N:1（跨库逻辑引用） | `yozora-anime` / `animes` | `anime_reviews.anime_id` → `animes.id` | 发表或修改前校验番剧已上架；个人评价与管理端列表批量回填番剧摘要 |

**建表 SQL**

```sql
CREATE TABLE anime_reviews (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    score SMALLINT NOT NULL,
    content VARCHAR(1024),
    like_count INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'NORMAL',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_anime_reviews_score CHECK (score BETWEEN 1 AND 10),
    CONSTRAINT chk_anime_reviews_like_count CHECK (like_count >= 0)
);

CREATE UNIQUE INDEX uk_anime_reviews_user_anime
    ON anime_reviews (user_id, anime_id)
    WHERE status <> 'DELETED';

CREATE INDEX idx_anime_reviews_anime_hot
    ON anime_reviews (anime_id, like_count DESC, created_at DESC, id DESC)
    WHERE status = 'NORMAL' AND content IS NOT NULL;

CREATE INDEX idx_anime_reviews_anime_latest
    ON anime_reviews (anime_id, created_at DESC, id DESC)
    WHERE status = 'NORMAL' AND content IS NOT NULL;

CREATE INDEX idx_anime_reviews_anime_score
    ON anime_reviews (anime_id, score DESC, created_at DESC, id DESC)
    WHERE status = 'NORMAL' AND content IS NOT NULL;

CREATE INDEX idx_anime_reviews_user_updated
    ON anime_reviews (user_id, updated_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_anime_reviews_manage_created
    ON anime_reviews (created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_anime_reviews_manage_anime
    ON anime_reviews (anime_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

COMMENT ON TABLE anime_reviews IS '番剧评分与短评表';
COMMENT ON COLUMN anime_reviews.id IS '评价主键 ID';
COMMENT ON COLUMN anime_reviews.anime_id IS '所属番剧 ID';
COMMENT ON COLUMN anime_reviews.user_id IS '评价用户 ID';
COMMENT ON COLUMN anime_reviews.score IS '番剧评分 (1-10)';
COMMENT ON COLUMN anime_reviews.content IS '短评正文内容 (纯打分时为空)';
COMMENT ON COLUMN anime_reviews.like_count IS '点赞总数';
COMMENT ON COLUMN anime_reviews.status IS '评价治理状态';
COMMENT ON COLUMN anime_reviews.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN anime_reviews.updated_at IS '更新时间 (UTC)';
```

---

## content_likes 表

存储跨子域共享的用户互动内容点赞关系（复合主键天然防重，统一承载短评及后续评论点赞）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `user_id` | `BIGINT` | `PK, NOT NULL` | 点赞用户 ID（逻辑关联 `yozora_user.user_accounts.id`） |
| `target_type` | `VARCHAR(32)` | `PK, NOT NULL` | 目标类型：`REVIEW`=番剧短评，`COMMENT`=评论或回复 |
| `target_id` | `BIGINT` | `PK, NOT NULL` | 目标主键 ID（`anime_reviews.id` 或 `comments.id`） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 点赞时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `content_likes_pkey` | 复合主键 | `(user_id, target_type, target_id)` | 保证同一用户不重复点赞同一内容，并支撑列表分页按 `user_id + target_type + target_id IN (...)` 批量回查点赞态及精准取消点赞 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（跨库逻辑引用） | `yozora-user` / `user_accounts` | `content_likes.user_id` → `user_accounts.id` | 仅普通用户账号可写入与删除点赞记录 |
| N:1（多态逻辑引用） | `yozora-interaction` / `anime_reviews` 等 | `(target_type, target_id)` → 目标表主键 | 通过 `target_type` 区分目标业务表，与目标表 `like_count` 同事务维护 |

**建表 SQL**

```sql
CREATE TABLE content_likes (
    user_id BIGINT NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    target_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, target_type, target_id)
);

COMMENT ON TABLE content_likes IS '用户互动内容通用点赞表';
COMMENT ON COLUMN content_likes.user_id IS '点赞用户 ID';
COMMENT ON COLUMN content_likes.target_type IS '点赞目标类型';
COMMENT ON COLUMN content_likes.target_id IS '点赞目标主键 ID';
COMMENT ON COLUMN content_likes.created_at IS '点赞时间 (UTC)';
```

---

## comments 表

存储番剧讨论区与分集评论区的两级扁平楼中楼评论与回复记录（双挂载单表统一承载，主楼 `root_id IS NULL`，子回复 `root_id = 主楼 ID`）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 评论主键 ID（应用层雪花算法生成） |
| `anime_id` | `BIGINT` | `NOT NULL` | 所属番剧 ID（逻辑关联 `yozora_anime.animes.id`，由服务端权威写入） |
| `target_type` | `VARCHAR(32)` | `NOT NULL` | 挂载目标类型：`ANIME`=番剧讨论区，`EPISODE`=分集评论区 |
| `target_id` | `BIGINT` | `NOT NULL` | 挂载目标主键 ID（`animes.id` 或 `episodes.id`） |
| `root_id` | `BIGINT` | — | 所属主楼评论 ID（主楼为 `NULL`，子回复指向主楼 `comments.id`） |
| `parent_id` | `BIGINT` | — | 直接回复的父评论 ID（主楼为 `NULL`，回复主楼时等于 `root_id`） |
| `reply_to_user_id` | `BIGINT` | — | 被回复评论作者用户 ID（主楼为 `NULL`，回复子回复时用于展示被回复者昵称） |
| `user_id` | `BIGINT` | `NOT NULL` | 发表用户 ID（逻辑关联 `yozora_user.user_accounts.id`） |
| `content` | `VARCHAR(2048)` | `NOT NULL` | 评论正文内容（业务上限 1000 字符，底层长度放宽兜底） |
| `reply_count` | `INTEGER` | `NOT NULL, DEFAULT 0, CHECK (reply_count >= 0)` | 正常子回复总数（仅主楼维护，与子回复变更同事务原子维护） |
| `like_count` | `INTEGER` | `NOT NULL, DEFAULT 0, CHECK (like_count >= 0)` | 点赞总数（非负约束兜底，与 `content_likes` 同事务维护） |
| `status` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'NORMAL'` | 治理状态：`NORMAL`=正常可见，`BLOCKED`=管理员屏蔽，`DELETED`=逻辑删除 |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC，点赞与回复计数变更不刷新该时间） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `comments_pkey` | 主键 | `(id)` | 支撑单条评论查询、按 `id ASC` 顺序加锁防死锁及管理端批量治理 |
| `idx_comments_target_hot` | 部分普通索引 | `(target_type, target_id, like_count DESC, created_at DESC, id DESC) WHERE root_id IS NULL AND status = 'NORMAL'` | 支撑 C 端主楼评论默认按热门（点赞数）倒序分页 |
| `idx_comments_target_latest` | 部分普通索引 | `(target_type, target_id, created_at DESC, id DESC) WHERE root_id IS NULL AND status = 'NORMAL'` | 支撑 C 端主楼评论按最新发布时间倒序分页 |
| `idx_comments_root_replies` | 部分普通索引 | `(root_id, created_at ASC, id ASC) WHERE root_id IS NOT NULL AND status = 'NORMAL'` | 支撑窗口函数一次性拉取各主楼前 3 条预览回复及展开子回复按时间正序分页 |
| `idx_comments_root_active` | 部分普通索引 | `(root_id) WHERE root_id IS NOT NULL AND status <> 'DELETED'` | 支撑删除主楼时快速定位并级联逻辑删除其下未删子回复 |
| `idx_comments_user_created` | 部分普通索引 | `(user_id, created_at DESC, id DESC) WHERE status <> 'DELETED'` | 支撑 C 端个人中心「我的评论」按创建时间倒序分页 |
| `idx_comments_manage_created` | 部分普通索引 | `(created_at DESC, id DESC) WHERE status <> 'DELETED'` | 支撑管理端评论列表默认倒序分页与时间范围筛选 |
| `idx_comments_manage_anime` | 部分普通索引 | `(anime_id, created_at DESC, id DESC) WHERE status <> 'DELETED'` | 支撑管理端按番剧维度筛选整部番及各分集评论 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（跨库逻辑引用） | `yozora-user` / `user_accounts` | `comments.user_id`、`reply_to_user_id` → `user_accounts.id` | C 端批量回填昵称与头像，管理端批量回填用户名与昵称 |
| N:1（跨库逻辑引用） | `yozora-anime` / `animes`、`episodes` | `anime_id` → `animes.id`、`target_id` → `animes.id`/`episodes.id` | 发表与回复前校验对应番剧或分集处于上架可用状态 |
| N:1（自引用） | `yozora-interaction` / `comments` | `root_id`、`parent_id` → `comments.id` | 两级楼中楼层级关系，删主楼级联逻辑删除未删子回复 |

**建表 SQL**

```sql
CREATE TABLE comments (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    target_id BIGINT NOT NULL,
    root_id BIGINT,
    parent_id BIGINT,
    reply_to_user_id BIGINT,
    user_id BIGINT NOT NULL,
    content VARCHAR(2048) NOT NULL,
    reply_count INTEGER NOT NULL DEFAULT 0,
    like_count INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'NORMAL',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_comments_reply_count CHECK (reply_count >= 0),
    CONSTRAINT chk_comments_like_count CHECK (like_count >= 0)
);

CREATE INDEX idx_comments_target_hot
    ON comments (target_type, target_id, like_count DESC, created_at DESC, id DESC)
    WHERE root_id IS NULL AND status = 'NORMAL';

CREATE INDEX idx_comments_target_latest
    ON comments (target_type, target_id, created_at DESC, id DESC)
    WHERE root_id IS NULL AND status = 'NORMAL';

CREATE INDEX idx_comments_root_replies
    ON comments (root_id, created_at ASC, id ASC)
    WHERE root_id IS NOT NULL AND status = 'NORMAL';

CREATE INDEX idx_comments_root_active
    ON comments (root_id)
    WHERE root_id IS NOT NULL AND status <> 'DELETED';

CREATE INDEX idx_comments_user_created
    ON comments (user_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_comments_manage_created
    ON comments (created_at DESC, id DESC)
    WHERE status <> 'DELETED';

CREATE INDEX idx_comments_manage_anime
    ON comments (anime_id, created_at DESC, id DESC)
    WHERE status <> 'DELETED';

COMMENT ON TABLE comments IS '番剧讨论区与分集评论表';
COMMENT ON COLUMN comments.id IS '评论主键 ID';
COMMENT ON COLUMN comments.anime_id IS '所属番剧 ID';
COMMENT ON COLUMN comments.target_type IS '挂载目标类型';
COMMENT ON COLUMN comments.target_id IS '挂载目标主键 ID';
COMMENT ON COLUMN comments.root_id IS '所属主楼评论 ID (主楼为空)';
COMMENT ON COLUMN comments.parent_id IS '直接回复的父评论 ID (主楼为空)';
COMMENT ON COLUMN comments.reply_to_user_id IS '被回复评论作者用户 ID (主楼为空)';
COMMENT ON COLUMN comments.user_id IS '发表用户 ID';
COMMENT ON COLUMN comments.content IS '评论正文内容';
COMMENT ON COLUMN comments.reply_count IS '正常子回复总数 (仅主楼维护)';
COMMENT ON COLUMN comments.like_count IS '点赞总数';
COMMENT ON COLUMN comments.status IS '评论治理状态';
COMMENT ON COLUMN comments.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN comments.updated_at IS '更新时间 (UTC)';
```

---

## outbox_events 表

通用事务发件箱事件表（由 `yozora-common-outbox` 统一读写与中继），保证 `yozora-interaction` 在更新 `anime_stats` 时与广播 `AnimeStatsChangedEvent` 同步搜索与排行榜的原子一致性。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成，复用为 AMQP `messageId`） |
| `exchange` | `VARCHAR(128)` | `NOT NULL` | 目标 RabbitMQ 交换机 |
| `routing_key` | `VARCHAR(128)` | `NOT NULL` | 目标路由键 |
| `event_type` | `VARCHAR(128)` | `NOT NULL` | 事件类型标识（如 `ANIME_STATS_CHANGED`） |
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
| 异步事件投递（无外键） | RabbitMQ `yozora.interaction.events` | `exchange`, `routing_key` | 中继按 Broker Confirm 确认后标 `SENT`，由下游 `yozora-search` 幂等消费更新统计索引 |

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
