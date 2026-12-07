# Yozora 项目概览

## 1. 项目定位

Yozora 是一个面向二次元番剧的在线点播与追番平台，提供**独立用户端**与**独立管理端**：

- 覆盖番剧资料维护（支持第三方主动导入与本地编辑）、管理端视频上传与异步 HLS 多清晰度转码播放、追番与观看进度管理、搜索榜单日历等内容发现，以及弹幕、评分、短评与评论等轻量社区能力。
- 不开放普通用户视频投稿。
- 定位为个人开发项目，不建设测试基础设施、监控告警、运维体系与集群高可用部署。
- AI 相关能力在主体业务完成后再独立规划，当前阶段不做任何接口、字段或模块预留。

---

## 2. 技术栈

### 后端与基础设施

| 类别 | 选型 | 说明 |
| :--- | :--- | :--- |
| 语言与构建 | Java 21 / Maven | 多模块工程，根包名 `com.nep.yozora` |
| 微服务框架 | Spring Boot 4.0.10 + Spring Cloud 2025.1.5 + Spring Cloud Alibaba 2025.1.0.0 | Gateway、OpenFeign、Nacos、Jackson 3 |
| 注册与配置中心 | Nacos 3.3.1 | 复用本地共享基础设施按需启停 |
| 持久层与迁移 | MyBatis-Plus 3.5.18.1 (Boot 4 Starter) + Flyway | 各业务服务独立管理本库迁移脚本 |
| 关系型数据库 | PostgreSQL 17 | 单实例下按服务拆分独立逻辑库 |
| 缓存 | Redis 7 | 按业务 Key 前缀隔离 |
| 消息队列 | RabbitMQ 4 | 跨服务异步事件解耦与异步转码任务调度 |
| 对象存储 | RustFS (S3 兼容) + AWS SDK v2 | 媒体与静态文件统一存储 |
| 搜索引擎 | Elasticsearch 9.2.2 (IK 分词) | 番剧全文检索 |
| 视频处理 | FFmpeg | 异步多清晰度 HLS 切片转码 |
| 接口文档 | SpringDoc OpenAPI 3.2.1 | 业务服务暴露 `/v3/api-docs`，网关统一聚合 Swagger UI |

### 前端

| 类别 | 选型 | 说明 |
| :--- | :--- | :--- |
| 工程组织 | pnpm workspace | 用户端与管理端独立应用，共享基础包 |
| 框架与语言 | React + TypeScript | 双端统一技术栈 |
| 样式 | Tailwind CSS | — |
| 请求与数据管理 | Axios + TanStack | 接口请求、服务端状态与路由管理 |
| 校验与本地状态 | Zod + Zustand | 表单/数据校验与轻量客户端状态 |
| 视频播放 | `hls.js` | 多清晰度 HLS 点播播放 |

---

## 3. 微服务划分与拓扑

项目按业务领域、数据所有权和负载特征划分为 **1 个网关 + 5 个业务微服务**：

```mermaid
flowchart TB
    Web["用户端 (React)"] --> GW["yozora-gateway"]
    Admin["管理端 (React)"] --> GW

    GW --> User["yozora-user\n认证 / 用户 / 管理员"]
    GW --> Anime["yozora-anime\n番剧 / 分集 / 标签 / 导入 / 日历"]
    GW --> File["yozora-file\n文件资产 / 分片上传 / FFmpeg HLS 转码"]
    GW --> Inter["yozora-interaction\n追番 / 收藏 / 历史进度 / 弹幕 / 评分 / 评论"]
    GW --> Search["yozora-search\nES 搜索 / 排行榜"]

    User --- PG1[("PG: yozora_user")]
    Anime --- PG2[("PG: yozora_anime")]
    File --- PG3[("PG: yozora_file")]
    Inter --- PG4[("PG: yozora_interaction")]

    File --- S3[("RustFS (S3)")]
    Search --- ES[("Elasticsearch")]
    Search --- Redis[("Redis")]

    Anime -. RabbitMQ .-> Search
    Inter -. RabbitMQ .-> Search
    Inter -. RabbitMQ .-> Anime
    File -. RabbitMQ .-> Anime
```

### 服务职责边界

| 服务名 | 领域职责 | 独立关系库 |
| :--- | :--- | :--- |
| `yozora-gateway` | 统一路由转发、CORS、限流、`X-Request-Id` 透传、网关统一异常响应、聚合 Swagger UI、无状态 Access Token 验签、路由级 `AccountType` 隔离与认证上下文透传 | 无 |
| `yozora-user` | 账号注册登录、双 Token 签发与会话管理、前后台角色与封禁管理、用户资料 | `yozora_user` |
| `yozora-anime` | 番剧与分集元数据、分类与标签、第三方资料主动导入（Bangumi 主源）与本地维护、番剧日历 | `yozora_anime` |
| `yozora-file` | 对象存储统一收口（图片与视频）、S3 分片直传协调、FFmpeg 异步转码与多清晰度 HLS 产物管理 | `yozora_file` |
| `yozora-interaction` | 追番状态、独立收藏、观看历史与播放进度、点播时间轴弹幕、番剧评分、短评、评论及点赞互动 | `yozora_interaction` |
| `yozora-search` | 番剧搜索索引维护与全文检索、多维度排行榜 | 无（以 ES + Redis 为主） |

---

## 4. 关键架构约定

### 仓库与模块边界

- 采用**单仓库**组织：后端为扁平式 Maven 多模块工程（`yozora-parent` 下包含 `yozora-common`、`yozora-gateway` 与各业务服务聚合模块，业务服务内部自拆 `-api` 契约模块与 `-server` 实现模块），前端为 `pnpm workspace`（用户端应用、管理端应用与共享基础包）。
- `yozora-common` 按技术栈边界拆分为 6 个公共子模块：`yozora-common-core`、`yozora-common-web`、`yozora-common-mybatis`、`yozora-common-redis`、`yozora-common-mq`、`yozora-common-feign`（均通过 Spring Boot 4 `AutoConfiguration.imports` 按需自动装配）；WebFlux 网关严禁引入 Servlet 专属的 `yozora-common-web` 与持久层模块。
- 跨服务同步调用仅通过提供方暴露的 `-api` 契约模块（依赖 `yozora-common-feign`，自动完成 `X-Request-Id` 与 `X-Account-*` 透传及下游 `ApiResponse` 错误还原为 `BusinessException`）进行，禁止直接依赖其他业务服务的 `-server` 实现。

### 数据隔离、持久层与一致性

- 4 个持有关系型数据的业务服务各自拥有独立的 PostgreSQL 逻辑库，严禁跨库 JOIN 与跨服务外键；跨服务关联仅保留目标业务主键 ID。
- 主键采用雪花 ID（MyBatis-Plus `DefaultIdentifierGenerator`，不设默认节点号，`datacenter-id` 统一配置、各服务显式声明各自 `worker-id`）；**对外 VO 统一显式将 ID 转为 `String`**，不做全局 `Long → String` 序列化。
- 不建公共实体父类；公共时间字段统一使用 UTC `OffsetDateTime`（对应 PG `TIMESTAMPTZ`），由 `strictInsertFill` / `strictUpdateFill` 自动填充 `createdAt` 与 `updatedAt`。
- 不引入 Seata 等重型分布式事务框架，跨服务联动统一采用**本地事务 + RabbitMQ 异步事件 + 消费幂等**保证最终一致。

### 中间件归属与访问约定

- **RustFS**：访问凭证与上传/资产管理收口在 `yozora-file`，其他服务仅保存文件引用标识或访问路径。
- **Elasticsearch**：索引读写收口在 `yozora-search`，其他服务不直接操作 ES。
- **Redis**：按 `yozora:<domain>:*` 前缀隔离并强制 TTL；标准读多写少查询采用 Spring Cache（`RedisCacheManager` + 原生 `RedisSerializer.json()`，复用 `spring.cache.redis.*` 并通过 `yozora.cache.ttl` 按缓存名覆盖 TTL），非标准数据结构、原子计数（Lua）、锁与显式无 `@class` 读写采用 `RedisHelper`（`StringRedisTemplate` + Jackson 3）互补并存。
- **RabbitMQ**：作为异步任务与跨服务领域事件总线，统一使用 Spring AMQP 4 `JacksonJsonMessageConverter`（Jackson 3）与不可变事件信封 `MqEvent<T>`；开启发送确认/退回告警、消费端指数退避重试与 `default-requeue-rejected: false`，死信采用共享交换机 `yozora.dlx` + 按消费服务按需声明 `<service>.dlq`，并在收发两端自动透传 `X-Request-Id` 至日志 MDC。

### 认证、前后台隔离与统一响应

- 身份采用双维度模型：**`AccountType`（`USER` / `ADMIN`）负责端与账号体系硬隔离 + `Set<String> roles` 负责细粒度角色扩展**。
- 采用**短效纯无状态 Access Token (JWT) + 持久化 Refresh Token (`auth_sessions`)** 模式。
- `yozora-gateway` 仅做本地无状态验签与路由级 `AccountType` 校验，**每次请求不查 Redis 校验会话或封禁**；验签后清洗外部同名请求头并向下游透传 `X-Account-Id`、`X-Account-Type`、`X-Account-Roles`；Servlet 业务服务通过 `AuthContextInterceptor` + `AuthContext`（`ThreadLocal`）解析与清理上下文。
- 续期、登出、封禁拦截与会话吊销统一在 `yozora-user` 的会话表上完成。
- 接口遵循 RESTful HTTP 状态码与 `ApiCode` 对齐，统一返回 `ApiResponse<T>`（含结构化参数校验 `FieldError`），所有面向用户与日志的错误提示文案统一使用中文。
- 日志采用 Spring Boot 原生 Logback 按天/按大小滚动配置（托管于 Nacos `shared-common.yaml`），并通过 `X-Request-Id` 请求头与 SLF4J MDC 实现网关与下游业务服务的轻量请求串联。

### 核心业务顶层选型

- **第三方资料导入**：以 Bangumi API 为主源，通过统一导入接口抽象解耦外部数据源；由管理员按需主动搜索导入，落库后以本地数据维护为主（支持按需手动刷新，不做全量定时爬取）。
- **视频上传与播放**：采用管理端 S3 分片预签名直传 RustFS 私有原片桶 -> RabbitMQ 异步驱动 FFmpeg 转码多清晰度 HLS -> 产物输出至公开只读播放桶，用户端通过 `hls.js` 直连拉流。
- **弹幕与追番边界**：弹幕采用纯 HTTP 点播时间轴模式（不引入 WebSocket 实时推送）；追番状态与收藏作为两个独立概念维护。
