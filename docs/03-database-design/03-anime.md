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
| 1:N（无外键） | `animes`（同库 `yozora_anime`） | `categories.id` → `animes.category_id` | 分类作为番剧主分类字典独立维护，删除分类前校验不存在未逻辑删除的关联番剧 |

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
| N:M（无外键） | `anime_tags`（同库 `yozora_anime`） | `tags.id` → `anime_tags.tag_id` | 标签作为题材字典独立维护，通过多对多关联表绑定番剧，删除标签时事务内同步解绑 |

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

---

## animes 表

存储番剧核心元数据、封面与头图文件引用、放送安排、连载状态及平台上下架状态（支持显式逻辑删除）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `title` | `VARCHAR(256)` | `NOT NULL` | 番剧中文标题（业务校验上限 120，库层放宽至 256） |
| `original_title` | `VARCHAR(256)` | | 番剧原名（业务校验上限 120，库层放宽至 256） |
| `aliases` | `JSONB` | `NOT NULL, DEFAULT '[]'::jsonb` | 番剧别名字符串数组（由 `PgJsonbTypeHandler` 映射 `List<String>`） |
| `summary` | `TEXT` | | 番剧简介（业务校验上限 2000） |
| `category_id` | `BIGINT` | `NOT NULL` | 所属主分类 ID（逻辑关联 `categories.id`） |
| `cover_file_id` | `BIGINT` | | 封面文件 ID（逻辑关联 `yozora_file.file_objects.id`） |
| `cover_object_key` | `VARCHAR(512)` | | 封面对象相对路径（读取时由 `FileUrlResolver` 拼接访问地址） |
| `banner_file_id` | `BIGINT` | | 头图文件 ID（逻辑关联 `yozora_file.file_objects.id`） |
| `banner_object_key` | `VARCHAR(512)` | | 头图对象相对路径（读取时由 `FileUrlResolver` 拼接访问地址） |
| `studio` | `VARCHAR(128)` | | 动画制作公司（业务校验上限 64，库层放宽至 128） |
| `region` | `VARCHAR(32)` | | 制作国家或地区：`JAPAN`=日本，`CHINA`=中国，`WESTERN`=欧美，`OTHER`=其他 |
| `release_date` | `DATE` | | 首播或上映日期 |
| `release_year` | `SMALLINT` | | 首播年份（未显式传参时由 `release_date` 自动推导） |
| `release_season` | `VARCHAR(32)` | | 放送季度：`WINTER`=冬季（1月），`SPRING`=春季（4月），`SUMMER`=夏季（7月），`AUTUMN`=秋季（10月） |
| `broadcast_weekday` | `VARCHAR(32)` | | 周更放送星期：`MONDAY`~`SUNDAY`（`java.time.DayOfWeek`） |
| `total_episodes` | `INTEGER` | | 总集数（业务范围 `1`~`9999`，未知时可空） |
| `broadcast_status` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'UPCOMING'` | 连载放送状态：`UPCOMING`=即将开播，`AIRING`=连载中，`FINISHED`=已完结 |
| `publish_status` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'DRAFT'` | 平台上下架状态：`DRAFT`=草稿，`PUBLISHED`=已上架，`OFFLINE`=已下架 |
| `deleted_at` | `TIMESTAMPTZ` | | 逻辑删除时间（UTC，`NULL` 表示未删除） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `idx_animes_public_latest` | 部分普通索引 | `(release_date DESC NULLS LAST, release_year DESC NULLS LAST, id DESC) WHERE deleted_at IS NULL AND publish_status = 'PUBLISHED'` | 支撑 C 端已发布番剧列表默认按首播时间倒序分页检索 |
| `idx_animes_public_filter` | 部分普通索引 | `(category_id, release_year, release_season, region, broadcast_status) WHERE deleted_at IS NULL AND publish_status = 'PUBLISHED'` | 支撑 C 端按分类、年份、季度、地区与连载状态组合筛选 |
| `idx_animes_calendar` | 部分普通索引 | `(broadcast_weekday, release_date DESC NULLS LAST, id DESC) WHERE deleted_at IS NULL AND publish_status = 'PUBLISHED' AND broadcast_status = 'AIRING' AND broadcast_weekday IS NOT NULL` | 支撑 C 端追番放送日历全量查询并按星期与首播日期排序 |
| `idx_animes_admin_query` | 部分普通索引 | `(publish_status, category_id, created_at DESC, id DESC) WHERE deleted_at IS NULL` | 支撑管理端按发布状态、分类筛选并按创建时间倒序分页 |
| `idx_animes_category_active` | 部分普通索引 | `(category_id) WHERE deleted_at IS NULL` | 支撑分类删除前快速校验是否存在未逻辑删除的关联番剧 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（无外键） | `categories`（同库 `yozora_anime`） | `animes.category_id` → `categories.id` | 每部番剧归属一个主分类 |
| N:M（无外键） | `tags`（经由 `anime_tags`） | `animes.id` → `anime_tags.anime_id` | 一部番剧可关联最多 20 个标签 |
| 1:N（无外键） | `episodes`（同库 `yozora_anime`） | `animes.id` → `episodes.anime_id` | 番剧逻辑删除时事务内级联逻辑删除关联分集 |
| N:1（跨库逻辑引用） | `yozora-file` / `file_objects` | `cover_file_id`、`banner_file_id` | 关联公开图片资产，替换或逻辑删除番剧后静默触发旧文件逻辑删除 |

**建表 SQL**

```sql
CREATE TABLE animes (
    id BIGINT PRIMARY KEY,
    title VARCHAR(256) NOT NULL,
    original_title VARCHAR(256),
    aliases JSONB NOT NULL DEFAULT '[]'::jsonb,
    summary TEXT,
    category_id BIGINT NOT NULL,
    cover_file_id BIGINT,
    cover_object_key VARCHAR(512),
    banner_file_id BIGINT,
    banner_object_key VARCHAR(512),
    studio VARCHAR(128),
    region VARCHAR(32),
    release_date DATE,
    release_year SMALLINT,
    release_season VARCHAR(32),
    broadcast_weekday VARCHAR(32),
    total_episodes INTEGER,
    broadcast_status VARCHAR(32) NOT NULL DEFAULT 'UPCOMING',
    publish_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_animes_public_latest ON animes (
    release_date DESC NULLS LAST,
    release_year DESC NULLS LAST,
    id DESC
)
WHERE deleted_at IS NULL
    AND publish_status = 'PUBLISHED';

CREATE INDEX idx_animes_public_filter ON animes (
    category_id,
    release_year,
    release_season,
    region,
    broadcast_status
)
WHERE deleted_at IS NULL
    AND publish_status = 'PUBLISHED';

CREATE INDEX idx_animes_calendar ON animes (
    broadcast_weekday,
    release_date DESC NULLS LAST,
    id DESC
)
WHERE deleted_at IS NULL
    AND publish_status = 'PUBLISHED'
    AND broadcast_status = 'AIRING'
    AND broadcast_weekday IS NOT NULL;

CREATE INDEX idx_animes_admin_query ON animes (
    publish_status,
    category_id,
    created_at DESC,
    id DESC
)
WHERE deleted_at IS NULL;

CREATE INDEX idx_animes_category_active ON animes (category_id)
WHERE deleted_at IS NULL;

COMMENT ON TABLE animes IS '番剧主表';
COMMENT ON COLUMN animes.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN animes.title IS '番剧中文标题';
COMMENT ON COLUMN animes.original_title IS '番剧原名';
COMMENT ON COLUMN animes.aliases IS '番剧别名列表';
COMMENT ON COLUMN animes.summary IS '番剧简介';
COMMENT ON COLUMN animes.category_id IS '所属主分类 ID';
COMMENT ON COLUMN animes.cover_file_id IS '封面文件 ID';
COMMENT ON COLUMN animes.cover_object_key IS '封面对象相对路径';
COMMENT ON COLUMN animes.banner_file_id IS '头图文件 ID';
COMMENT ON COLUMN animes.banner_object_key IS '头图对象相对路径';
COMMENT ON COLUMN animes.studio IS '动画制作公司';
COMMENT ON COLUMN animes.region IS '制作国家或地区';
COMMENT ON COLUMN animes.release_date IS '首播或上映日期';
COMMENT ON COLUMN animes.release_year IS '首播年份';
COMMENT ON COLUMN animes.release_season IS '放送季度';
COMMENT ON COLUMN animes.broadcast_weekday IS '周更放送星期';
COMMENT ON COLUMN animes.total_episodes IS '总集数';
COMMENT ON COLUMN animes.broadcast_status IS '连载放送状态';
COMMENT ON COLUMN animes.publish_status IS '平台上下架状态';
COMMENT ON COLUMN animes.deleted_at IS '逻辑删除时间 (UTC)';
COMMENT ON COLUMN animes.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN animes.updated_at IS '更新时间 (UTC)';
```

---

## anime_tags 表

存储番剧与标签的多对多关联关系（使用复合主键天然防重）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `anime_id` | `BIGINT` | `PK, NOT NULL` | 番剧 ID（逻辑关联 `animes.id`） |
| `tag_id` | `BIGINT` | `PK, NOT NULL` | 标签 ID（逻辑关联 `tags.id`） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 关联创建时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `anime_tags_pkey` | 复合主键 | `(anime_id, tag_id)` | 保证同一番剧不重复绑定同一标签，并支撑按番剧批量加载关联标签与编辑重建 |
| `idx_anime_tags_tag_anime` | 普通索引 | `(tag_id, anime_id)` | 支撑 C 端按多标签 `AND` 交集检索番剧以及删除标签时按 `tag_id` 快速解绑 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（无外键） | `animes`（同库 `yozora_anime`） | `anime_tags.anime_id` → `animes.id` | 番剧逻辑删除时同步清理对应关联记录 |
| N:1（无外键） | `tags`（同库 `yozora_anime`） | `anime_tags.tag_id` → `tags.id` | 标签物理删除时同步解绑对应关联记录 |

**建表 SQL**

```sql
CREATE TABLE anime_tags (
    anime_id BIGINT NOT NULL,
    tag_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (anime_id, tag_id)
);

CREATE INDEX idx_anime_tags_tag_anime ON anime_tags (tag_id, anime_id);

COMMENT ON TABLE anime_tags IS '番剧标签关联表';
COMMENT ON COLUMN anime_tags.anime_id IS '番剧 ID';
COMMENT ON COLUMN anime_tags.tag_id IS '标签 ID';
COMMENT ON COLUMN anime_tags.created_at IS '关联创建时间 (UTC)';
```

---

## episodes 表

存储番剧下的分集元数据、排序权重与独立上下架状态（支持显式逻辑删除）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `anime_id` | `BIGINT` | `NOT NULL` | 所属番剧 ID（逻辑关联 `animes.id`） |
| `episode_type` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'MAIN'` | 分集类型：`MAIN`=正片，`SP`=特别篇/OVA/总集篇，`PV`=预告/宣传片 |
| `episode_number` | `VARCHAR(32)` | `NOT NULL` | 分集编号（如 `1`、`7.5`、`SP1`，业务校验上限 16，库层放宽至 32，同番剧同类型下大小写不敏感唯一） |
| `title` | `VARCHAR(256)` | | 分集标题（业务校验上限 120，库层放宽至 256） |
| `original_title` | `VARCHAR(256)` | | 分集原名（业务校验上限 120，库层放宽至 256） |
| `summary` | `TEXT` | | 分集简介（业务校验上限 1000） |
| `air_date` | `DATE` | | 首播日期 |
| `active_video_id` | `BIGINT` | | 当前生效视频 ID（逻辑关联 `episode_videos.id`，为空表示暂无可播视频；分集实际时长由生效视频单一数据源提供） |
| `sort_order` | `INTEGER` | `NOT NULL, DEFAULT 0` | 排序权重（升序排前，业务范围 `0`~`99999`，新增未传时按当前最大值 `+10` 自动追加） |
| `publish_status` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'DRAFT'` | 平台上下架状态：`DRAFT`=草稿，`PUBLISHED`=已上架，`OFFLINE`=已下架 |
| `deleted_at` | `TIMESTAMPTZ` | | 逻辑删除时间（UTC，`NULL` 表示未删除） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_episodes_anime_type_number` | 部分函数唯一索引 | `(anime_id, episode_type, LOWER(episode_number)) WHERE deleted_at IS NULL` | 保证同番剧同类型下未删除分集编号大小写不敏感唯一，支撑批量新增前按联合键查重及删后重号 |
| `idx_episodes_public_list` | 部分普通索引 | `(anime_id, sort_order ASC, id ASC) WHERE deleted_at IS NULL AND publish_status = 'PUBLISHED'` | 支撑 C 端分集列表按排序权重升序查询及番剧列表/日历/详情聚合统计已上架正片集数 |
| `idx_episodes_admin_list` | 部分普通索引 | `(anime_id, sort_order ASC, id ASC) WHERE deleted_at IS NULL` | 支撑管理端分集列表查询、查询当前最大排序权重以及删除番剧时按 `anime_id` 级联逻辑删除 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（无外键） | `animes`（同库 `yozora_anime`） | `episodes.anime_id` → `animes.id` | 每个分集归属一部番剧；番剧逻辑删除时同步级联逻辑删除其下未删分集 |
| 1:N（无外键） | `episode_videos`（同库 `yozora_anime`） | `episodes.id` → `episode_videos.episode_id`、`episodes.active_video_id` → `episode_videos.id` | 一集对应多个视频转码版本，`active_video_id` 指向当前生效版本；分集逻辑删除时清空指针并将关联未删视频标入冷却期 |

**建表 SQL**

```sql
CREATE TABLE episodes (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    episode_type VARCHAR(32) NOT NULL DEFAULT 'MAIN',
    episode_number VARCHAR(32) NOT NULL,
    title VARCHAR(256),
    original_title VARCHAR(256),
    summary TEXT,
    air_date DATE,
    active_video_id BIGINT,
    sort_order INTEGER NOT NULL DEFAULT 0,
    publish_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uk_episodes_anime_type_number ON episodes (
    anime_id,
    episode_type,
    LOWER(episode_number)
)
WHERE deleted_at IS NULL;

CREATE INDEX idx_episodes_public_list ON episodes (anime_id, sort_order ASC, id ASC)
WHERE deleted_at IS NULL
    AND publish_status = 'PUBLISHED';

CREATE INDEX idx_episodes_admin_list ON episodes (anime_id, sort_order ASC, id ASC)
WHERE deleted_at IS NULL;

COMMENT ON TABLE episodes IS '番剧分集表';
COMMENT ON COLUMN episodes.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN episodes.anime_id IS '所属番剧 ID';
COMMENT ON COLUMN episodes.episode_type IS '分集类型';
COMMENT ON COLUMN episodes.episode_number IS '分集编号';
COMMENT ON COLUMN episodes.title IS '分集标题';
COMMENT ON COLUMN episodes.original_title IS '分集原名';
COMMENT ON COLUMN episodes.summary IS '分集简介';
COMMENT ON COLUMN episodes.air_date IS '首播日期';
COMMENT ON COLUMN episodes.active_video_id IS '当前生效视频 ID';
COMMENT ON COLUMN episodes.sort_order IS '排序权重';
COMMENT ON COLUMN episodes.publish_status IS '平台上下架状态';
COMMENT ON COLUMN episodes.deleted_at IS '逻辑删除时间 (UTC)';
COMMENT ON COLUMN episodes.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN episodes.updated_at IS '更新时间 (UTC)';
```

---

## episode_videos 表

存储分集关联的视频转码版本、多清晰度 HLS 产物元数据、冷却期淘汰状态及下游文件资产清理进度（支持无缝换源与冷却期内回滚切换）。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `episode_id` | `BIGINT` | `NOT NULL` | 所属分集 ID（逻辑关联 `episodes.id`） |
| `source_file_id` | `BIGINT` | `NOT NULL` | 私有原片文件 ID（逻辑关联 `yozora_file.file_objects.id`） |
| `job_id` | `BIGINT` | `NOT NULL, UNIQUE` | 文件异步处理任务 ID（逻辑关联 `yozora_file.file_process_jobs.id`） |
| `status` | `VARCHAR(32)` | `NOT NULL, DEFAULT 'PROCESSING'` | 视频处理状态：`PROCESSING`=转码中，`READY`=已就绪，`FAILED`=转码失败 |
| `duration_seconds` | `INTEGER` | | 视频实际时长（秒，由转码探针产出，作为分集时长唯一数据源） |
| `source_width` | `INTEGER` | | 原片宽度（像素） |
| `source_height` | `INTEGER` | | 原片高度（像素） |
| `master_playlist_key` | `VARCHAR(512)` | | 公开桶 HLS 主清单相对路径（读取时由 `FileUrlResolver` 拼接访问地址） |
| `variants` | `JSONB` | `NOT NULL, DEFAULT '[]'::jsonb` | 多清晰度档位元数据数组（由 `PgJsonbTypeHandler` 映射 `List<VideoHlsVariantDTO>`） |
| `error_message` | `VARCHAR(1000)` | | 转码失败错误信息（截断上限 1000 字符） |
| `finished_at` | `TIMESTAMPTZ` | | 转码完成时间（UTC，成功或失败终态写入） |
| `replaced_at` | `TIMESTAMPTZ` | | 淘汰进入冷却期时间（UTC；被新源替换、主动解绑或分集删除时写入，冷却期内切回生效时置空） |
| `deleted_at` | `TIMESTAMPTZ` | | 逻辑删除时间（UTC；过冷却期/失败保留期由定时任务锁定或管理端主动废弃时写入，非空后不可再激活或重试） |
| `cleaned_at` | `TIMESTAMPTZ` | | 下游资产清理完成时间（UTC；批量通知 `yozora-file` 逻辑删除任务产物与未复用原片成功后回写） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_episode_videos_job_id` | 唯一索引 | `(job_id)` | 支撑转码终态事件按 `job_id` 精确定位并防止同一转码任务重复绑定 |
| `uk_episode_videos_episode_processing` | 部分唯一索引 | `(episode_id) WHERE status = 'PROCESSING' AND deleted_at IS NULL` | 数据库级保证同一分集同时最多存在一条在途转码记录，防止并发绑定与重试冲突 |
| `idx_episode_videos_episode_list` | 部分普通索引 | `(episode_id, created_at DESC, id DESC) WHERE deleted_at IS NULL` | 支撑管理端分集视频版本倒序列表、分集列表批量统计在途转码状态及删除分集批量淘汰 |
| `idx_episode_videos_stale_processing` | 部分普通索引 | `(updated_at ASC) WHERE status = 'PROCESSING' AND deleted_at IS NULL` | 支撑定时对账任务按最早更新时间捞取超时滞留的在途记录 |
| `idx_episode_videos_gc_replaced` | 部分普通索引 | `(replaced_at ASC) WHERE deleted_at IS NULL AND replaced_at IS NOT NULL` | 支撑定时清理任务批量锁定已超过冷却期的淘汰记录 |
| `idx_episode_videos_gc_failed` | 部分普通索引 | `(finished_at ASC) WHERE status = 'FAILED' AND deleted_at IS NULL` | 支撑定时清理任务批量锁定已超过保留期的失败记录 |
| `idx_episode_videos_pending_cleanup` | 部分普通索引 | `(deleted_at ASC) WHERE deleted_at IS NOT NULL AND cleaned_at IS NULL` | 支撑定时清理任务分批捞取待通知 `yozora-file` 逻辑删除的已锁定记录并兜底失败重试 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（无外键） | `episodes`（同库 `yozora_anime`） | `episode_videos.episode_id` → `episodes.id` | 每个视频版本归属一个分集，生效版本由 `episodes.active_video_id` 指向 |
| N:1（跨库逻辑引用） | `yozora-file` / `file_objects` | `episode_videos.source_file_id` → `file_objects.id` | 关联私有原片资产，过冷却期锁定且无其他未删版本复用时批量通知逻辑删除 |
| 1:1（跨库逻辑引用） | `yozora-file` / `file_process_jobs` | `episode_videos.job_id` → `file_process_jobs.id` | 关联对应 `VIDEO_HLS` 异步转码任务，过冷却期锁定后批量通知逻辑删除 |

**建表 SQL**

```sql
ALTER TABLE episodes
    ADD COLUMN active_video_id BIGINT;

ALTER TABLE episodes
    DROP COLUMN duration_seconds;

COMMENT ON COLUMN episodes.active_video_id IS '当前生效视频 ID';

CREATE TABLE episode_videos (
    id BIGINT PRIMARY KEY,
    episode_id BIGINT NOT NULL,
    source_file_id BIGINT NOT NULL,
    job_id BIGINT NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PROCESSING',
    duration_seconds INTEGER,
    source_width INTEGER,
    source_height INTEGER,
    master_playlist_key VARCHAR(512),
    variants JSONB NOT NULL DEFAULT '[]'::jsonb,
    error_message VARCHAR(1000),
    finished_at TIMESTAMPTZ,
    replaced_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    cleaned_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uk_episode_videos_job_id ON episode_videos (job_id);

CREATE UNIQUE INDEX uk_episode_videos_episode_processing ON episode_videos (episode_id)
WHERE status = 'PROCESSING'
    AND deleted_at IS NULL;

CREATE INDEX idx_episode_videos_episode_list ON episode_videos (episode_id, created_at DESC, id DESC)
WHERE deleted_at IS NULL;

CREATE INDEX idx_episode_videos_stale_processing ON episode_videos (updated_at ASC)
WHERE status = 'PROCESSING'
    AND deleted_at IS NULL;

CREATE INDEX idx_episode_videos_gc_replaced ON episode_videos (replaced_at ASC)
WHERE deleted_at IS NULL
    AND replaced_at IS NOT NULL;

CREATE INDEX idx_episode_videos_gc_failed ON episode_videos (finished_at ASC)
WHERE status = 'FAILED'
    AND deleted_at IS NULL;

CREATE INDEX idx_episode_videos_pending_cleanup ON episode_videos (deleted_at ASC)
WHERE deleted_at IS NOT NULL
    AND cleaned_at IS NULL;

COMMENT ON TABLE episode_videos IS '分集视频版本表';
COMMENT ON COLUMN episode_videos.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN episode_videos.episode_id IS '所属分集 ID';
COMMENT ON COLUMN episode_videos.source_file_id IS '私有原片文件 ID';
COMMENT ON COLUMN episode_videos.job_id IS '文件处理任务 ID';
COMMENT ON COLUMN episode_videos.status IS '视频处理状态';
COMMENT ON COLUMN episode_videos.duration_seconds IS '视频实际时长 (秒)';
COMMENT ON COLUMN episode_videos.source_width IS '原片宽度 (像素)';
COMMENT ON COLUMN episode_videos.source_height IS '原片高度 (像素)';
COMMENT ON COLUMN episode_videos.master_playlist_key IS 'HLS 主清单对象路径';
COMMENT ON COLUMN episode_videos.variants IS '多清晰度档位列表';
COMMENT ON COLUMN episode_videos.error_message IS '转码失败错误信息';
COMMENT ON COLUMN episode_videos.finished_at IS '转码完成时间 (UTC)';
COMMENT ON COLUMN episode_videos.replaced_at IS '淘汰进入冷却期时间 (UTC)';
COMMENT ON COLUMN episode_videos.deleted_at IS '逻辑删除时间 (UTC)';
COMMENT ON COLUMN episode_videos.cleaned_at IS '下游资产清理完成时间 (UTC)';
COMMENT ON COLUMN episode_videos.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN episode_videos.updated_at IS '更新时间 (UTC)';
```

---

## anime_external_mappings 表

存储本站番剧与外部公开数据源（如 Bangumi）的关联映射、定时追更开关与最近一次同步结果。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `anime_id` | `BIGINT` | `NOT NULL` | 本站番剧 ID（逻辑关联 `animes.id`） |
| `source` | `VARCHAR(32)` | `NOT NULL` | 外部数据源标识：`BANGUMI` |
| `external_id` | `VARCHAR(64)` | `NOT NULL` | 外部源条目 ID（如 Bangumi Subject ID） |
| `external_url` | `VARCHAR(512)` | | 外部源详情页链接 |
| `auto_sync_enabled` | `BOOLEAN` | `NOT NULL, DEFAULT TRUE` | 是否允许定时自动追更 |
| `episode_sync_offset` | `INTEGER` | `NOT NULL, DEFAULT 0` | 分集增量拉取分页游标偏移（支持长篇连载跨次推进与尾部回看） |
| `last_sync_status` | `VARCHAR(32)` | | 最近一次同步状态：`SUCCEEDED`=成功，`FAILED`=失败 |
| `last_sync_error` | `VARCHAR(500)` | | 最近一次同步失败原因摘要 |
| `last_synced_at` | `TIMESTAMPTZ` | | 最近一次同步时间（UTC） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_anime_external_source_id` | 唯一约束 | `(source, external_id)` | 保证同一外部源条目不被重复导入或同时绑定多部番剧，并支撑搜索/日历候选列表批量查重 |
| `uk_anime_external_anime_source` | 唯一约束 | `(anime_id, source)` | 保证单部番剧在同数据源下仅保留唯一映射，支撑按番剧读取/更新/解绑外源映射 |
| `idx_anime_external_auto_sync` | 普通索引 | `(source, auto_sync_enabled, last_synced_at ASC NULLS FIRST, id ASC)` | 支撑定时追更任务按最久未同步顺序扫描开启自动追更的番剧 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（无外键） | `animes`（同库 `yozora_anime`） | `anime_external_mappings.anime_id` → `animes.id` | 番剧逻辑删除时通过同事务事件同步清理关联映射以释放外部 ID |

**建表 SQL**

```sql
CREATE TABLE anime_external_mappings (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    source VARCHAR(32) NOT NULL,
    external_id VARCHAR(64) NOT NULL,
    external_url VARCHAR(512),
    auto_sync_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    episode_sync_offset INTEGER NOT NULL DEFAULT 0,
    last_sync_status VARCHAR(32),
    last_sync_error VARCHAR(500),
    last_synced_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_anime_external_source_id UNIQUE (source, external_id),
    CONSTRAINT uk_anime_external_anime_source UNIQUE (anime_id, source)
);

CREATE INDEX idx_anime_external_auto_sync
    ON anime_external_mappings (source, auto_sync_enabled, last_synced_at ASC NULLS FIRST, id ASC);

COMMENT ON TABLE anime_external_mappings IS '番剧外部数据源映射表';
COMMENT ON COLUMN anime_external_mappings.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN anime_external_mappings.anime_id IS '本站番剧 ID';
COMMENT ON COLUMN anime_external_mappings.source IS '外部数据源标识';
COMMENT ON COLUMN anime_external_mappings.external_id IS '外部源条目 ID';
COMMENT ON COLUMN anime_external_mappings.external_url IS '外部源详情页链接';
COMMENT ON COLUMN anime_external_mappings.auto_sync_enabled IS '是否允许定时自动追更';
COMMENT ON COLUMN anime_external_mappings.episode_sync_offset IS '分集增量拉取分页游标偏移';
COMMENT ON COLUMN anime_external_mappings.last_sync_status IS '最近一次同步结果状态';
COMMENT ON COLUMN anime_external_mappings.last_sync_error IS '最近一次同步失败原因';
COMMENT ON COLUMN anime_external_mappings.last_synced_at IS '最近一次同步时间 (UTC)';
COMMENT ON COLUMN anime_external_mappings.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN anime_external_mappings.updated_at IS '更新时间 (UTC)';
```

---

## episode_external_mappings 表

存储本站分集与外部源分集 ID 的精确映射，避免外部源分集重命名或重新排序后产生重复分集。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `anime_id` | `BIGINT` | `NOT NULL` | 所属本站番剧 ID |
| `episode_id` | `BIGINT` | `NOT NULL` | 本站分集 ID（逻辑关联 `episodes.id`） |
| `source` | `VARCHAR(32)` | `NOT NULL` | 外部数据源标识：`BANGUMI` |
| `external_episode_id` | `VARCHAR(64)` | `NOT NULL` | 外部源分集 ID |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `uk_episode_external_source_id` | 唯一约束 | `(source, external_episode_id)` | 保证同一外部源分集不重复映射到本地多条分集 |
| `uk_episode_external_episode_source` | 唯一约束 | `(episode_id, source)` | 保证单集在同数据源下映射唯一 |
| `idx_episode_external_anime_source` | 普通索引 | `(anime_id, source)` | 支撑单番增量同步时一次性批量加载该番全部已有分集映射 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| N:1（无外键） | `episodes`（同库 `yozora_anime`） | `episode_external_mappings.episode_id` → `episodes.id` | 番剧或分集逻辑删除及换绑外部条目时同步清理关联分集映射 |

**建表 SQL**

```sql
CREATE TABLE episode_external_mappings (
    id BIGINT PRIMARY KEY,
    anime_id BIGINT NOT NULL,
    episode_id BIGINT NOT NULL,
    source VARCHAR(32) NOT NULL,
    external_episode_id VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_episode_external_source_id UNIQUE (source, external_episode_id),
    CONSTRAINT uk_episode_external_episode_source UNIQUE (episode_id, source)
);

CREATE INDEX idx_episode_external_anime_source
    ON episode_external_mappings (anime_id, source);

COMMENT ON TABLE episode_external_mappings IS '分集外部数据源映射表';
COMMENT ON COLUMN episode_external_mappings.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN episode_external_mappings.anime_id IS '所属本站番剧 ID';
COMMENT ON COLUMN episode_external_mappings.episode_id IS '本站分集 ID';
COMMENT ON COLUMN episode_external_mappings.source IS '外部数据源标识';
COMMENT ON COLUMN episode_external_mappings.external_episode_id IS '外部源分集 ID';
COMMENT ON COLUMN episode_external_mappings.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN episode_external_mappings.updated_at IS '更新时间 (UTC)';
```

---

## anime_sync_jobs 表

记录批量导入、批量增量同步与定时自动追更任务的执行进度、统计计数与逐条结果明细。

**字段**

| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK` | 主键 ID（应用层雪花算法生成） |
| `job_type` | `VARCHAR(32)` | `NOT NULL` | 任务类型：`BATCH_IMPORT`=批量导入，`BATCH_SYNC`=批量同步，`SCHEDULED_SYNC`=定时追更 |
| `source` | `VARCHAR(32)` | `NOT NULL` | 外部数据源标识：`BANGUMI` |
| `trigger_source` | `VARCHAR(32)` | `NOT NULL` | 触发来源：`MANUAL`=人工触发，`SCHEDULED`=定时调度 |
| `sync_mode` | `VARCHAR(32)` | `NOT NULL` | 字段合并策略：`FILL_MISSING`=仅补缺，`OVERWRITE_METADATA`=覆写元数据 |
| `status` | `VARCHAR(32)` | `NOT NULL` | 执行状态：`PENDING`=待执行，`RUNNING`=执行中，`SUCCEEDED`=全部成功，`PARTIAL_FAILED`=部分失败，`FAILED`=全部失败 |
| `total_count` | `INTEGER` | `NOT NULL, DEFAULT 0` | 计划处理总条目数 |
| `processed_count` | `INTEGER` | `NOT NULL, DEFAULT 0` | 已处理条目数 |
| `succeeded_count` | `INTEGER` | `NOT NULL, DEFAULT 0` | 成功条目数 |
| `failed_count` | `INTEGER` | `NOT NULL, DEFAULT 0` | 失败条目数 |
| `skipped_count` | `INTEGER` | `NOT NULL, DEFAULT 0` | 跳过条目数（如已导入或未绑定映射） |
| `results` | `JSONB` | `NOT NULL, DEFAULT '[]'::jsonb` | 逐条执行明细列表（`List<AnimeSyncJobItemResult>`） |
| `error_message` | `VARCHAR(500)` | | 任务级错误摘要 |
| `operator_id` | `BIGINT` | | 触发任务的管理员 ID（定时任务为空） |
| `started_at` | `TIMESTAMPTZ` | | 任务开始时间（UTC） |
| `finished_at` | `TIMESTAMPTZ` | | 任务结束时间（UTC） |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |

**索引**

| 索引名 | 类型 | 字段 | 理由 |
| :--- | :--- | :--- | :--- |
| `idx_anime_sync_jobs_query` | 普通索引 | `(job_type, status, created_at DESC, id DESC)` | 支撑管理端按任务类型与状态筛选并按创建时间倒序分页检索 |
| `idx_anime_sync_jobs_created` | 普通索引 | `(created_at DESC, id DESC)` | 支撑管理端默认倒序分页查看全部同步任务历史 |

**关系**

| 关系 | 目标服务/表 | 逻辑关联字段 | 说明 |
| :--- | :--- | :--- | :--- |
| 逻辑关联（无外键） | `yozora_user.user_accounts` | `operator_id` | 标识触发批量任务的管理员账号（定时任务为空） |

**建表 SQL**

```sql
CREATE TABLE anime_sync_jobs (
    id BIGINT PRIMARY KEY,
    job_type VARCHAR(32) NOT NULL,
    source VARCHAR(32) NOT NULL,
    trigger_source VARCHAR(32) NOT NULL,
    sync_mode VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    total_count INTEGER NOT NULL DEFAULT 0,
    processed_count INTEGER NOT NULL DEFAULT 0,
    succeeded_count INTEGER NOT NULL DEFAULT 0,
    failed_count INTEGER NOT NULL DEFAULT 0,
    skipped_count INTEGER NOT NULL DEFAULT 0,
    results JSONB NOT NULL DEFAULT '[]'::jsonb,
    error_message VARCHAR(500),
    operator_id BIGINT,
    started_at TIMESTAMPTZ,
    finished_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_anime_sync_jobs_query
    ON anime_sync_jobs (job_type, status, created_at DESC, id DESC);
CREATE INDEX idx_anime_sync_jobs_created
    ON anime_sync_jobs (created_at DESC, id DESC);

COMMENT ON TABLE anime_sync_jobs IS '番剧批量导入与同步任务表';
COMMENT ON COLUMN anime_sync_jobs.id IS '主键 ID (雪花算法)';
COMMENT ON COLUMN anime_sync_jobs.job_type IS '同步任务类型';
COMMENT ON COLUMN anime_sync_jobs.source IS '外部数据源标识';
COMMENT ON COLUMN anime_sync_jobs.trigger_source IS '任务触发来源';
COMMENT ON COLUMN anime_sync_jobs.sync_mode IS '字段合并策略';
COMMENT ON COLUMN anime_sync_jobs.status IS '任务执行状态';
COMMENT ON COLUMN anime_sync_jobs.total_count IS '计划处理总条目数';
COMMENT ON COLUMN anime_sync_jobs.processed_count IS '已处理条目数';
COMMENT ON COLUMN anime_sync_jobs.succeeded_count IS '成功条目数';
COMMENT ON COLUMN anime_sync_jobs.failed_count IS '失败条目数';
COMMENT ON COLUMN anime_sync_jobs.skipped_count IS '跳过条目数';
COMMENT ON COLUMN anime_sync_jobs.results IS '逐条执行明细结果列表';
COMMENT ON COLUMN anime_sync_jobs.error_message IS '任务级错误摘要';
COMMENT ON COLUMN anime_sync_jobs.operator_id IS '触发任务的管理员 ID (定时任务为空)';
COMMENT ON COLUMN anime_sync_jobs.started_at IS '任务开始时间 (UTC)';
COMMENT ON COLUMN anime_sync_jobs.finished_at IS '任务结束时间 (UTC)';
COMMENT ON COLUMN anime_sync_jobs.created_at IS '创建时间 (UTC)';
COMMENT ON COLUMN anime_sync_jobs.updated_at IS '更新时间 (UTC)';
```
