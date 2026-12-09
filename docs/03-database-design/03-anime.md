# 番剧服务数据库设计（`yozora_anime`）

本文档归档 `yozora-anime` 服务在独立逻辑库 `yozora_anime` 下已落地的表结构与索引定义。

---

## categories 表

存储番剧主频道分类字典（单层扁平结构，支持按编码与排序权重维护）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `code` | `VARCHAR(64)` | `NOT NULL, UNIQUE` | 分类唯一编码（小写英文、数字与连字符，业务校验上限 32，库层放宽至 64 兜底） |
| `name` | `VARCHAR(64)` | `NOT NULL` | 分类名称（业务校验上限 32，库层放宽至 64 兜底，大小写不敏感唯一） |
| `sort_order` | `INTEGER` | `NOT NULL, DEFAULT 0` | 排序权重（升序排前，业务范围 `0`~`99999`） |
| `status` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'ENABLED'` | 启用状态：`ENABLED`=启用，`DISABLED`=停用 |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_categories_code` | 唯一约束 | `(code)` | 保证分类业务编码全局唯一，支撑按编码精准定位与防重 |
| `uk_categories_name_lower` | 函数唯一索引 | `(LOWER(name))` | 保证分类名称大小写不敏感唯一，防止出现同名重复分类 |
| `idx_categories_status_sort` | 普通索引 | `(status, sort_order ASC, id ASC)` | 支撑 C 端公开启用分类全量查询与管理端按状态筛选排序 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| 1:N（无外键） | 后续番剧主表（同库 `yozora_anime`） | `categories.id` | 分类作为番剧主分类字典独立维护，后续由番剧主表以 `category_id` 逻辑关联 |

**建表 SQL**

```sql
CREATE TABLE categories (
    id BIGINT PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(64) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_categories_code UNIQUE (code)
);

CREATE UNIQUE INDEX uk_categories_name_lower ON categories (LOWER(name));
CREATE INDEX idx_categories_status_sort ON categories (status, sort_order ASC, id ASC);

COMMENT ON TABLE categories IS '番剧分类表';
COMMENT ON COLUMN categories.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN categories.code IS '分类唯一编码';
COMMENT ON COLUMN categories.name IS '分类名称';
COMMENT ON COLUMN categories.sort_order IS '排序权重';
COMMENT ON COLUMN categories.status IS '启用状态';
COMMENT ON COLUMN categories.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN categories.updated_at IS '更新时间 (UTC)';
```

---

## tags 表

存储番剧题材与风格标签字典（单层扁平结构，支持推荐展示标记与批量导入）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `name` | `VARCHAR(64)` | `NOT NULL` | 标签名称（业务校验上限 32，库层放宽至 64 兜底，大小写不敏感唯一） |
| `featured` | `BOOLEAN` | `NOT NULL, DEFAULT FALSE` | 是否推荐展示（`true`=推荐优先展示，`false`=普通标签） |
| `sort_order` | `INTEGER` | `NOT NULL, DEFAULT 0` | 排序权重（升序排前，业务范围 `0`~`99999`） |
| `status` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'ENABLED'` | 启用状态：`ENABLED`=启用，`DISABLED`=停用 |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_tags_name_lower` | 函数唯一索引 | `(LOWER(name))` | 保证标签名称大小写不敏感唯一，并支撑批量新增前按 `LOWER(name) IN (...)` 查重 |
| `idx_tags_status_sort` | 普通索引 | `(status, featured DESC, sort_order ASC, id ASC)` | 支撑 C 端启用标签列表及管理端按状态、推荐标记筛选并按推荐优先排序 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:M（无外键） | 后续番剧关联表（同库 `yozora_anime`） | `tags.id` | 标签作为题材字典独立维护，后续通过多对多关联表与番剧主表逻辑关联 |

**建表 SQL**

```sql
CREATE TABLE tags (
    id BIGINT PRIMARY KEY,
    name VARCHAR(64) NOT NULL,
    featured BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uk_tags_name_lower ON tags (LOWER(name));
CREATE INDEX idx_tags_status_sort ON tags (status, featured DESC, sort_order ASC, id ASC);

COMMENT ON TABLE tags IS '番剧标签表';
COMMENT ON COLUMN tags.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN tags.name IS '标签名称';
COMMENT ON COLUMN tags.featured IS '是否推荐展示';
COMMENT ON COLUMN tags.sort_order IS '排序权重';
COMMENT ON COLUMN tags.status IS '启用状态';
COMMENT ON COLUMN tags.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN tags.updated_at IS '更新时间 (UTC)';
```
