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
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `anime_stats_pkey` | 主键 | `(anime_id)` | 支撑番剧详情页互动概览按 `anime_id` 单点查询及收藏增减时按主键原子 Upsert 计数 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| 1:1（跨库逻辑引用） | `yozora-anime` / `animes` | `anime_stats.anime_id` → `animes.id` | 一部番剧最多对应一条统计行，首次发生收藏时惰性初始化 |

**建表 SQL**

```sql
CREATE TABLE anime_stats (
    anime_id BIGINT PRIMARY KEY,
    favorite_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_anime_stats_favorite_count CHECK (favorite_count >= 0)
);

COMMENT ON TABLE anime_stats IS '番剧互动统计表';
COMMENT ON COLUMN anime_stats.anime_id IS '番剧 ID';
COMMENT ON COLUMN anime_stats.favorite_count IS '收藏人数';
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
