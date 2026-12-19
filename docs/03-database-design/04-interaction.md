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
