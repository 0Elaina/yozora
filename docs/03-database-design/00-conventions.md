# 数据库与建表通用约定

本文档定义 Yozora 项目全部 PostgreSQL 17 逻辑库与建表迁移的通用基线约定。

---

## 1. 逻辑库隔离与数据边界

- 单 PostgreSQL 17 实例按业务服务拆分为 4 个独立逻辑库：`yozora_user`、`yozora_anime`、`yozora_file`、`yozora_interaction`。
- 严禁跨库 JOIN 与跨服务物理外键；跨服务关联仅保留目标主键 ID（`BIGINT`），跨库一致性通过本地事务 + RabbitMQ 异步事件 + 幂等消费保障。
- 各业务服务通过 Flyway 独立管理 `src/main/resources/db/migration/` 下的迁移脚本，命名格式为 `V{版本号}__{下划线描述}.sql`；已执行的迁移脚本严禁就地修改，后续结构演进必须新增版本脚本。

---

## 2. 表、字段与索引命名

- 表名使用全小写下划线复数名词（如 `file_objects`），字段名使用全小写下划线。
- 主键统一为 `BIGINT`，由应用层 MyBatis-Plus `DefaultIdentifierGenerator` 雪花算法生成，不使用数据库自增序列。
- 约束与索引命名规范：
  - 唯一约束：`uk_<表名>_<语义>`
  - 普通索引与部分索引：`idx_<表名>_<语义>`
- 每条索引须对应明确的真实查询场景；涉及状态过滤的高频扫描优先使用 PostgreSQL 原生部分索引（Partial Index，例如 `WHERE status = 'DELETED' AND purged_at IS NULL`）压缩索引体积。

---

## 3. 枚举存储与字段长度兜底

- **语义化大写字符串枚举**：全项目枚举字段统一使用语义化大写字符串 `VARCHAR`（如 `'PUBLIC'`、`'AVAILABLE'`、`'ADMIN'`），与 Java `Enum` 直接映射，保证直查数据库与日志排查的可读性，避免整数编码冲突。
- **字段长度适度放宽（底层兜底）**：数据库字段长度与约束仅作底层存储兜底，须**适度宽于上层业务校验上限**（例如业务校验原始文件名上限 255 字符时，表字段放宽至 `VARCHAR(512)`；枚举列放宽至 `VARCHAR(32)` 或 `VARCHAR(64)`），避免上层业务规则调整频繁触发 `ALTER TABLE`。

---

## 4. 时间字段与注释规范

- 全部时间字段统一使用 `TIMESTAMPTZ` 并存储 UTC 时间（Java 对应 `OffsetDateTime`）。
- 实体不继承公共父类，各表按需声明 `created_at` 与 `updated_at`（默认 `CURRENT_TIMESTAMP`，应用层由 MyBatis-Plus `MetaObjectHandler` 自动填充）。
- 每张表及每个字段均须通过 `COMMENT ON TABLE` 与 `COMMENT ON COLUMN` 补充中文注释。
