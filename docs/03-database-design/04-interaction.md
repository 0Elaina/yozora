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
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `anime_stats_pkey` | 主键 | `(anime_id)` | 支撑番剧详情页互动概览按 `anime_id` 单点查询及收藏/弹幕增减时按主键原子 Upsert 计数 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| 1:1（跨库逻辑引用） | `yozora-anime` / `animes` | `anime_stats.anime_id` → `animes.id` | 一部番剧最多对应一条统计行，首次发生收藏或发送弹幕时惰性初始化 |

**建表 SQL**

```sql
CREATE TABLE anime_stats (
    anime_id BIGINT PRIMARY KEY,
    favorite_count INTEGER NOT NULL DEFAULT 0,
    danmaku_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_anime_stats_favorite_count CHECK (favorite_count >= 0),
    CONSTRAINT chk_anime_stats_danmaku_count CHECK (danmaku_count >= 0)
);

COMMENT ON TABLE anime_stats IS '番剧互动统计表';
COMMENT ON COLUMN anime_stats.anime_id IS '番剧 ID';
COMMENT ON COLUMN anime_stats.favorite_count IS '收藏人数';
COMMENT ON COLUMN anime_stats.danmaku_count IS '可见弹幕总数';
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
