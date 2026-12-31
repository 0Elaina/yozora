# Yozora 上下文索引

## 项目简介

Yozora 是基于 Spring Boot + Spring Cloud 的二次元在线番剧播放与追番平台，包含独立用户端与独立管理端，不开放普通用户视频投稿；定位为个人开发项目（不做运维监控、集群高可用与重型测试基建，按需保留轻量快速单元测试覆盖核心逻辑），AI 能力在主体业务完成后再独立规划，当前不做预留。

## 技术栈基线

- **后端**：Java 21、Maven 多模块（`com.nep.yozora`）、Spring Boot 4.0.10、Spring Cloud 2025.1.5、Spring Cloud Alibaba 2025.1.0.0（Nacos + Gateway + OpenFeign + Jackson 3）、MyBatis-Plus 3.5.18.1（Boot 4 Starter）、Flyway、SpringDoc OpenAPI 3.2.1、AWS SDK v2、FFmpeg
- **中间件（复用 `/home/nepgear/001-Own/01-Dev/dev-infra`）**：PostgreSQL 17、Redis 7、RabbitMQ 4、RustFS (S3)、Elasticsearch 9.2.2 (IK)；Nacos 3.3.1（`profiles: ["microservice"]`，端口 `8848`/`9848`/`8880`，Client API 免鉴权）按需启停
- **前端**：pnpm workspace（`apps/web` 用户端 + `apps/admin` 管理端 + `packages/ui` + `packages/shared`）、React 19、TypeScript 7、Vite 8、Tailwind CSS v4、shadcn/ui（Radix UI + Lucide Icons）、React Router、Axios、TanStack Query / Table、React Hook Form、Zod、Zustand、dayjs、Motion、Embla Carousel、Sonner、Recharts、ArtPlayer（含弹幕与 HLS 插件）+ `hls.js`、Biome、Vitest

## 文档索引

### 顶层与工程规范
- [docs/01-project-overview.md](docs/01-project-overview.md)：项目定位、技术栈、6 服务拓扑与顶层架构约定
- [docs/02-feature-requirements.md](docs/02-feature-requirements.md)：用户端与管理端功能需求清单与范围边界
- [docs/04-api-design/00-error-codes.md](docs/04-api-design/00-error-codes.md)：全局统一响应结构与 `ApiCode` 错误码表
- [docs/05-engineering-guide.md](docs/05-engineering-guide.md)：工具链、基础设施复用、端口规划、Nacos 配置分层与 CI/Git 规范
- [docs/03-database-design/00-conventions.md](docs/03-database-design/00-conventions.md)：PostgreSQL 建表、命名、类型与索引通用约定

### 数据库设计
- [docs/03-database-design/01-file.md](docs/03-database-design/01-file.md)：`yozora_file` 库（`file_objects`、`file_upload_sessions`、`outbox_events`）
- [docs/03-database-design/02-user.md](docs/03-database-design/02-user.md)：`yozora_user` 库（`user_accounts`、`user_profiles`、`auth_sessions`、`user_oauth_identities`、`outbox_events`）
- [docs/03-database-design/03-anime.md](docs/03-database-design/03-anime.md)：`yozora_anime` 库（`categories`、`tags`、`animes`、`anime_tags`、`episodes`、`episode_videos`、`anime_external_mappings`、`episode_external_mappings`、`outbox_events`）
- [docs/03-database-design/04-interaction.md](docs/03-database-design/04-interaction.md)：`yozora_interaction` 库（`anime_stats`、`user_favorites`、`episode_progresses`、`watch_histories`、`danmakus`、`anime_reviews`、`content_likes`、`comments`、`outbox_events`）

### 接口契约
- [docs/04-api-design/01-file-api.md](docs/04-api-design/01-file-api.md)：文件资产双端直传、管理与内部 Feign 接口
- [docs/04-api-design/02-auth-api.md](docs/04-api-design/02-auth-api.md)：双端认证、会话管理与管理员自助接口
- [docs/04-api-design/03-user-api.md](docs/04-api-design/03-user-api.md)：用户个人中心、管理端普通用户治理与内部用户查询接口
- [docs/04-api-design/04-anime-category-api.md](docs/04-api-design/04-anime-category-api.md)：番剧分类 C 端查询与管理端治理接口
- [docs/04-api-design/05-anime-tag-api.md](docs/04-api-design/05-anime-tag-api.md)：番剧标签 C 端查询与管理端治理接口
- [docs/04-api-design/06-anime-catalog-api.md](docs/04-api-design/06-anime-catalog-api.md)：番剧目录检索、详情、日历与管理端治理接口
- [docs/04-api-design/07-anime-episode-api.md](docs/04-api-design/07-anime-episode-api.md)：番剧分集查询与管理端维护接口
- [docs/04-api-design/08-file-multipart-api.md](docs/04-api-design/08-file-multipart-api.md)：管理端大文件分片直传接口
- [docs/04-api-design/10-anime-episode-video-api.md](docs/04-api-design/10-anime-episode-video-api.md)：番剧分集公开播放源、管理端全局转码列表与视频版本治理接口
- [docs/04-api-design/11-interaction-favorite-api.md](docs/04-api-design/11-interaction-favorite-api.md)：番剧收藏与详情页互动概览接口
- [docs/04-api-design/12-interaction-watch-api.md](docs/04-api-design/12-interaction-watch-api.md)：分集播放进度上报查询与番剧观看历史管理接口
- [docs/04-api-design/13-interaction-danmaku-api.md](docs/04-api-design/13-interaction-danmaku-api.md)：分集点播时间轴弹幕与管理端内容治理接口
- [docs/04-api-design/14-interaction-review-api.md](docs/04-api-design/14-interaction-review-api.md)：番剧评分、短评、共享点赞与管理端评价治理接口
- [docs/04-api-design/15-interaction-comment-api.md](docs/04-api-design/15-interaction-comment-api.md)：番剧讨论区与分集评论、两级楼中楼回复、点赞与管理端评论治理接口
- [docs/04-api-design/16-search-api.md](docs/04-api-design/16-search-api.md)：番剧全文搜索、标题联想与管理端 ES 索引零停机重建/手动同步接口
- [docs/04-api-design/17-ranking-api.md](docs/04-api-design/17-ranking-api.md)：番剧多维度排行榜查询与管理端缓存刷新接口
- [docs/04-api-design/18-anime-sync-api.md](docs/04-api-design/18-anime-sync-api.md)：管理端外部番剧源检索预览、单部导入、外源映射管理与单部增量同步接口
- [docs/04-api-design/19-admin-stats-api.md](docs/04-api-design/19-admin-stats-api.md)：管理端用户、番剧、文件转码与社区互动领域概览及趋势统计接口

## 长期架构约定

- **服务拓扑与模块拆分**：划分为 `yozora-gateway`、`yozora-user`（含 Auth）、`yozora-anime`、`yozora-file`（对象存储与转码）、`yozora-interaction`、`yozora-search`；各业务服务内部自拆 `-api` 与 `-server`，不建顶级 `yozora-api`；`yozora-common` 按技术栈拆分为 8 个自动装配模块（含 `yozora-common-outbox`；网关仅按需引入 `core` 与 `jwt`，无关系库服务不引入 `mybatis`/`outbox`）。
- **服务内分包约定**：多子域业务服务统一采用 `config/` + `common/`（跨子域共享底座）+ 垂直业务子域分包，严格保持单向依赖（业务子域 → `common` → `config`），禁止反向依赖或同服务混用两套分包体系。
- **数据隔离与一致性**：PostgreSQL 按服务拆分 4 个独立逻辑库，严禁跨库 JOIN 与外键，跨服务仅存主键 ID；统一雪花主键（对外 VO 显式转 `String`）、UTC `TIMESTAMPTZ`、不建公共实体父类；全后端 4 个有关系库服务统一采用本地事务 + 通用 `outbox_events` + RabbitMQ 异步事件 + 幂等消费保证最终一致。
- **无状态鉴权与前后台隔离**：身份由 `AccountType`（`USER`/`ADMIN` 端隔离）+ 单角色 `role` 组成；C 端支持邮箱验证码注册登录（关闭无邮箱纯用户名注册、自动分配唯一 `username`、密码/验证码双模式登录、忘记密码重置、个人中心换绑邮箱及 `password_hash` 可空首设密码，基于 `spring-boot-starter-mail` 标准 SMTP 与 Redis/Lua 原子核销）与 GitHub / Google OAuth 2.0 登录绑定（Authorization Code + PKCE S256 + Redis `GETDEL` 一次性 `state`/`ticket` + 发起浏览器 `yozora_oauth_nonce` 防 Login CSRF Cookie + 网关统一回调 + Apache HttpClient 5 可选代理，仅采信可信已验证邮箱——Google 仅采信 Gmail/Googlemail 或 Workspace `hd` 邮箱，不做登录时同邮箱隐式自动关联、支持无密码首登自动注册、个人中心安全页所有凭据敏感操作统一执行“有密码验密码 / 无密码验当前绑定邮箱 6 位安全验证码”再认证与解绑防锁死护栏），B 端严格独立仅账密登录；短效 Access Token 在网关本地无状态验签并透传上下文头（每次请求不查 Redis），Refresh Token 由 `yozora-user` 会话表管理轮转、吊销与定时物理清理（C 端显式支持 `COOKIE`/`JSON` 对称传输，B 端强制 `HttpOnly` Cookie，内置 Redis 短宽限窗口容忍并发刷新）；跨服务 `/internal/**` 内部接口通过 `X-Internal-Token` 共享密钥做常量时间比对（未配置时 fail-closed 拒绝，网关剥离外部同名头）；管理端不建设多级管理员后台增删改与角色分配。
- **公共能力复用**：统一 `ApiResponse<T>` / RESTful 状态码 / 命令查询分离与中文提示文案；请求串联（`X-Request-Id` + MDC）、入站网关 Redis 限流、出站三方 HTTP（Apache HttpClient 5）、Redis（`yozora:<domain>:*` + 强制 TTL，缓存读写复用 `RedisHelper`，全库分布式锁与出站限流统一复用 Redisson 与 `DistributedLockHelper`）、RabbitMQ（直接收发领域事件 + 原生 `MessageProperties` + 重试 + 共享死信交换机）、通用 Transactional Outbox（`yozora-common-outbox`，PG `FOR UPDATE SKIP LOCKED` 短事务租约抢占 + 租约 CAS 围栏 + `afterCommit` 异步快发 + Broker Publisher Confirm 校验 + 连续失败熔断与封顶指数退避自愈及定期清理）、OpenFeign 与聚合 Swagger UI 统一复用 `yozora-common` 与成熟三方库。
- **编码风格约束**：避免在业务类定义无意义的私有常量与私有辅助方法——调优参数入配置，跨处复用的稳定常量归公共常量类，单处使用的字面量与简短逻辑直接行内书写。
- **文件底座边界**：`yozora-file` 定位为通用对象存储与无状态媒体处理底座，只管传输协议、魔数防伪、体积配额、桶安全及 FFmpeg 转码/安全目录清理执行，不维护重复的任务状态机；单文件预签名上传意图暂存 Redis（TTL 自动过期），确认转正时拷贝至独立 UUID 候选键并由主键唯一插入选定正式 `file_objects` 记录（仅 `AVAILABLE`/`DELETED` 两态，仅在可确认未中选时清理候选对象）；大文件分片会话缩为 `INITIATED`/`COMPLETED` 两态并信任私有桶 S3 生命周期自动中止未合并分片；上游绑定统一经 `FileAssetHelper` 先行调用 `batch-claim`（行锁 + `bound_at IS NULL` 强制单文件一次性独占认领，禁止重复 ID 与跨业务复用）再业务落库，已绑定原片重试统一走 `getFile` 只读校验；废弃文件与目录清理统一经公共 `FileCleanupOutboxHelper` 在业务事务内写 `MediaCleanupRequestedEvent`（事务外认领后落库失败则于独立短事务静默补偿），超时未认领及已删文件由 `FileCleanupTask` 互斥自动回收；内部另提供受域名白名单、内网 IP 防 SSRF、有界流限额与 Tika 魔数校验保护的远程图片 URL 转存接口（`POST /internal/v1/files/import-url`）；视频转码与废弃媒体清理通过 `yozora-common-outbox` + RabbitMQ 驱动，`yozora-anime` 的 `episode_videos` 为唯一转码业务状态权威源（含 `source_file_id` 全局独占唯一约束、`attempt_count` 防乱序围栏与 `output_prefix`），`yozora-file` 无状态消费 `VideoTranscodeRequestedEvent` 在 `<outputPrefix><executionId>/` 不可变子目录执行 FFmpeg 多清晰度 HLS 转码后经本地 `outbox_events` 可靠广播 `VideoTranscodeFinishedEvent`（`yozora-anime` 仅允许 `PROCESSING` 态结合 `attempt_count` 原子回写终态，并将未被采纳的迟到/重复成功产物子目录自动写入清理 Outbox 回收），并消费 `MediaCleanupRequestedEvent` 校验 `hls/` 安全前缀护栏后清理废弃原片与 HLS 目录。
- **核心业务边界**：番剧资料以本地库为展示与精修权威源，同时在 `yozora-anime` 内置可插拔外部公开 API 同步子域（首期 Bangumi API v0，不做网页爬虫），支持管理端搜索/当季放送表预览、幂等单部导入（默认 `DRAFT`、封面经 `yozora-file` 连接层 DNS Pinning 转存失败降级落草稿、标签默认仅匹配已有启用字典且可选去噪复用 `TagService` 批量创建、分集完整分页同步 `MAIN`/`SP`/`PV`）、映射绑定解绑、增量同步（默认 `FILL_MISSING` 保护手改字段与封面并刷新动态进展与新增分集，可选 `OVERWRITE_METADATA`，不改上下架状态且不删分集与视频）及已关联未完结番剧的定时追更；视频采用管理端分片直传私有桶 + FFmpeg 异步转码至公开只读 HLS 桶；弹幕为纯 HTTP 点播时间轴（单列 `status` 承载 `NORMAL`/`HIDDEN`/`DELETED` 三态治理与逻辑删除，网关对发送路径单独低频限流，不引入 Redis）；评分与短评采用单表合一 `anime_reviews`（`1~10` 整数分必填、短评正文可选，单列 `status` 承载 `NORMAL`/`BLOCKED`/`DELETED` 三态，被屏蔽移出统计且禁止用户修改或删除）；评论采用 `ANIME`/`EPISODE` 双挂载与两级扁平楼中楼单表 `comments`（主楼列表附带前 3 条预览回复，`anime_stats.comment_count` 仅统计 `NORMAL` 主楼数，主楼屏蔽整楼隐藏可无损恢复、删主楼级联逻辑删除未删子回复，网关对发表与回复路径单独低频限流）；短评与评论点赞统一复用 `content_likes` 通用点赞表；收藏以轻量管理为主，不维护多态追番状态；观看历史与分集进度采用双表无代理键复合主键解耦（清理观看历史不清除分集断点与粘性已看标记）；番剧互动统计（`anime_stats`）由 `yozora-interaction` 独占维护，不回写 `yozora-anime`，对外按独立顶层资源前缀路由避免网关通配冲突；番剧搜索由 `yozora-search` 独占维护 ES 索引（官方 `ElasticsearchClient` + 统一别名 `yozora_animes` + 仅索引已上架番剧与启用标签 + 封面存相对路径动态解析），通过 `yozora.anime.events` 与 `yozora.interaction.events` 双端事务后置瘦事件驱动消费端批量反查权威快照同步（元数据全量 Upsert/删除、统计局部更新），综合热度基于现有四项互动统计可配置加权、评分排序按可配置最低评分人数门槛分级，并由管理端提供 Redis 互斥锁零停机异步全量重建（含窗口期增量补刷）与手动批量同步接口；多维度番剧排行榜由 `yozora-search` 的 `ranking` 子域基于 ES 权威索引计算并通过 Redis 版本化 Top 100 快照 Cache-Aside 缓存（支持 `HOT`/`AIRING`/`SCORE`/`FAVORITE`/`DANMAKU` 五维度与按分类切分，高分榜严格执行 `minRatingCount` 门槛，通过 `AnimeIndexRebuiltEvent` 在全量重建后自动失效并提供管理端 O(1) 手动刷新入口）。
- **前端双端底座与鉴权约定**：`@yozora/shared` 保持纯 TypeScript（不耦合 React），统一收口响应类型、错误码、`ApiError`、`createHttpClient`（Bearer 注入、`ApiResponse` 解包、会话纪元与账号围栏 401 单飞刷新重放、403 账号封禁/停用强制下线）、纯内存 Zustand Auth Store（双端统一 `COOKIE` 刷新模式 + 同源 `BroadcastChannel` 跨标签页同步）、跨端单文件预签名直传协议（`presign -> 无凭证 PUT -> complete`）、双端认证与业务领域接口客户端、Zod 表单规则与基础工具；`@yozora/ui` 通过官方 shadcn CLI 维护无头组件原语，并提供 OKLCH 视觉与液态玻璃主题令牌、跨端主题系统（`light`/`dark`/`system` + `index.html` 防闪烁内联脚本）、原创几何 `Y` 字标、基于 `react-easy-crop` 的跨端通用 `ImageCropDialog`、基于 `react-day-picker` 的中文 `DatePicker` 与统一状态视图；`apps/web`（默认深色、非阻塞冷启动静默续期）与 `apps/admin`（默认浅色、阻塞式路由守卫、基于 `@tanstack/react-table` v9 的轻量 `DataTable` 分页表格壳与通用 `ConfirmDialog`）统一采用 `app/` + `layouts/` + `lib/` + `features/<domain>/` 组织方式。
- **配置与 Git 规范**：Nacos 命名空间固定 `yozora-dev`，遵循 `application.yml` < `Nacos shared-*.yaml` < `Nacos <service>.yaml` < 本地共享/单服务私有配置覆盖，同步镜像存放在 `config/nacos/`；以 `next` 作为当前长期演进主干（原 `main` 并行保留），采用 GitHub Flow 短分支（`feat/*` / `fix/*`）向 `next` 提 PR 合并与 `type(scope): 中文摘要` 提交；正式文档只记稳定事实与已落地契约，`CONTEXT.md` 纳入 Git 追踪（不混入 `docs/`），`AGENTS.md` 保持本地忽略不入 Git。
