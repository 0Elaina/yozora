# Yozora 本地工程指南

## 1. 本地工具链要求

| 工具 | 当前本机基线 | 用途 |
| :--- | :--- | :--- |
| JDK | OpenJDK 21 | 后端微服务编译与运行 |
| Maven | 3.10+ | 后端多模块构建 |
| Node.js | 24.x | 前端构建与本地开发服务 |
| pnpm | 12.x | 前端 workspace 依赖管理 |
| FFmpeg | 9.x | `yozora-file` 本地异步 HLS 转码 |
| Docker / Docker Compose | 本地引擎 | 共享中间件容器运行 |

---

## 2. 基础设施复用（dev-infra）

本项目直接复用本机共享中间件项目 `/home/nepgear/001-Own/01-Dev/dev-infra`（共享网络 `dev_infra_network`），不在项目内重复部署数据库与消息中间件。

### 已有共享服务

| 中间件 | 宿主机端口 | 在本项目中的用途 |
| :--- | :--- | :--- |
| PostgreSQL 17 | `5432` | 承载 4 个服务独立逻辑库 |
| Redis 7 | `6379` | 业务缓存、排行榜、限流等（按 Key 前缀隔离） |
| RustFS (S3) | `9000` (API) / `9001` (Console) | 私有原片桶与公开只读 HLS/静态资源桶 |
| Elasticsearch 9.2.2 (IK) | `9200` | `yozora-search` 番剧全文检索索引 |
| RabbitMQ 4 | `5672` (AMQP) / `15672` (Web) | 转码任务队列与跨服务领域事件总线 |

### Nacos 按需启停约定

- Nacos 镜像版本为 `nacos/nacos-server:v3.3.1`，统一归入 `dev-infra` 的 `docker-compose.yml`，通过 Docker Compose `profiles: ["microservice"]` 按需启停，避免日常开发非微服务项目时常驻占用内存。
- 单机模式（`MODE=standalone`），使用内置 Derby 并挂载 Docker 命名卷 `dev_nacos_data` 持久化 `/home/nacos/data`；本地开发关闭 Client API 鉴权（`NACOS_AUTH_ENABLE=false`），同时按 Nacos 3.x 启动要求在 `dev-infra/.env` 注入 `NACOS_AUTH_TOKEN` 与 Identity 键值（控制台初始化账密为 `nacos` / `nacos`）。
- 宿主机端口映射：`8848`（HTTP / 注册与配置主端口）、`9848`（gRPC 客户端通信端口）、`8880`（Web 控制台，映射容器内 `8080` 以避开 `yozora-gateway`）。
- 启动示例（在 `dev-infra` 目录执行）：`docker compose --profile microservice up -d`。

---

## 3. PostgreSQL 逻辑库规划

在共享 PostgreSQL 实例中为 4 个有状态业务服务建立独立逻辑库（由各自服务的 Flyway 管理表结构迁移）：

| 逻辑库名 | 归属服务 |
| :--- | :--- |
| `yozora_user` | `yozora-user` |
| `yozora_anime` | `yozora-anime` |
| `yozora_file` | `yozora-file` |
| `yozora_interaction` | `yozora-interaction` |

---

## 4. 应用端口规划

### 后端服务

| 服务名 | 默认端口 | 说明 |
| :--- | :--- | :--- |
| `yozora-gateway` | `8080` | 前后端统一 API 入口 |
| `yozora-user` | `8081` | 认证、用户与管理员服务 |
| `yozora-anime` | `8082` | 番剧、分集、标签与导入服务 |
| `yozora-file` | `8083` | 文件资产、分片上传与 FFmpeg 转码服务 |
| `yozora-interaction` | `8084` | 追番、收藏、进度、弹幕与社区互动服务 |
| `yozora-search` | `8085` | 搜索与排行榜服务 |

### 前端应用

| 应用 | 默认开发地址 | 说明 |
| :--- | :--- | :--- |
| 用户端（`@yozora/web`） | `http://web.localhost:5173` | 面向普通用户的追番与播放站（`frontend/` 下执行 `pnpm dev:web`） |
| 管理端（`@yozora/admin`） | `http://admin.localhost:5174` | 面向管理员的资料、视频与内容治理后台（`frontend/` 下执行 `pnpm dev:admin`） |

双端本地采用对称 `.localhost` 子域（`web.localhost` 与 `admin.localhost`，现代系统与浏览器原生解析免改 `hosts`）以配合 host-only Cookie 隔离会话（生产部署对应使用独立子域如 `www.` 与 `admin.`）；双端 Vite 开发服务默认将 `/api` 代理至本地网关 `http://localhost:8080`（可通过各应用 `.env.local` 中的 `VITE_API_PROXY_TARGET` 覆盖）。在 `frontend/` 根目录可执行 `pnpm dev` 同时启动双端开发服务，或统一执行 `pnpm typecheck`、`pnpm lint`、`pnpm test` 与 `pnpm build`。

---

## 5. 配置与环境变量来源约定

- **Nacos 命名规范**：在 Nacos 控制台创建独立命名空间，**命名空间 ID 与名称均固定为 `yozora-dev`**（切勿留空生成随机 UUID），Group 使用 `DEFAULT_GROUP`；Data ID 采用无环境后缀命名，公共配置按能力拆分为 `shared-common.yaml`、`shared-mybatis.yaml`、`shared-redis.yaml`、`shared-mq.yaml`、`shared-feign.yaml`（各服务按需导入），单服务动态配置命名为 `<service-name>.yaml`（如网关路由、CORS 与 Swagger UI 聚合配置；聚合文档统一访问 `http://localhost:8080/swagger-ui.html`）。
- **配置加载优先级（后者覆盖前者）**：`src/main/resources/application.yml`（入 Git） → `Nacos: shared-*.yaml`（按需） → `Nacos: <service-name>.yaml` → `backend/config/application-common-dev.yml`（跨服务共享本地敏感配置） → `<service>/config/application-dev.yml`（单服务独有私有配置与最高优先级覆盖）。
- **本地私有配置与 Nacos 镜像目录**：
  - 仓库在 `backend/config-templates/` 下维护全套脱敏配置模板（`nacos/` 包含全部公共与单服务 Nacos 配置模板，`local/` 包含 `application-common-dev.example.yml` 及单服务私有凭证样例），新环境可据此一键还原配置。
  - 跨服务共享的本地中间件密码、JWT 密钥与跨服务 `/internal/**` 共享鉴权密钥（`yozora.internal.auth.token`，未配置时内部接口默认 fail-closed 拒绝）统一维护在唯一一份 `backend/config/application-common-dev.yml`，避免在多个服务间重复配置。
  - 各服务独有的敏感凭证（如 RustFS AK/SK、初始管理员账密）与单服务临时调试覆盖存放在 `<service>/config/application-dev.yml`，由 `application.yml` 通过 `spring.config.import` 显式导入（兼容从 `backend/` 根目录与服务子目录启动）。
  - 便于同步维护的 Nacos 配置镜像放在各服务的 `config/nacos/`（公共镜像在 `backend/config/nacos/`，其中 `shared-common.yaml` 统一托管优雅停机 `server.shutdown: graceful`、Actuator `liveness`/`readiness` 探针暴露与 Spring Boot 原生 Logback 滚动日志策略：`logs/<service>.log`，单文件 50MB、保留 14 天、总上限 1GB），避免命名冲突被 Spring Boot 自动误加载。
  - 所有 `**/config/` 与 `logs/` 目录均由 `backend/.gitignore` 忽略，不提交至 Git 仓库。
- **网络信任边界与端口绑定**：`yozora-gateway`（`8080`）为唯一对外 HTTP 入口；5 个业务服务（`8081`~`8085`）信任网关验签后透传的 `X-Account-*` 身份头，本地开发默认在 `application.yml` 绑定 `server.address: ${SERVER_ADDRESS:127.0.0.1}` 与 `spring.cloud.nacos.discovery.ip: ${NACOS_DISCOVERY_IP:127.0.0.1}` 防止局域网绕过网关直连；容器或服务器部署时按需通过环境变量切换绑定地址并由内网/安全组严格限制仅允许网关与同网段微服务访问业务端口。
- **本地启动顺序**：`dev-infra` 基础设施（含 `--profile microservice`） → 业务微服务（`user` / `anime` / `file` / `interaction` / `search`） → `yozora-gateway` → 前端应用。
  - **后端一键启停**：执行 `./backend/scripts/dev.sh up` 可后台一键拉起 6 个后端服务并等待 Actuator 健康就绪（已有 Fat JAR 直接秒启，缺 JAR 自动清理打包，修改后端代码后传 `--build` 执行 `clean package` 干净重编；支持 `down` 优雅停机、`restart`、`clean` 清理构建产物、`status` 与 `logs <服务名>`，清理与全量重编前自动校验无运行中托管服务）。
  - **全栈一键启停**：在仓库根目录执行 `./dev.sh`（等价 `./dev.sh up`，可选 `--build`，另支持 `down` / `restart` / `clean` / `status`）先拉起全部后端并等待就绪，随后前台启动 `pnpm dev` 双端前端；按 `Ctrl+C` 自动优雅停止前后端全部服务。
- **开发环境可重置演示数据（两阶段）**：首次使用前将 `backend/scripts/dev-seed/.env.example` 复制为 `.env.local`（已入 `.gitignore`）并填入本机凭据（或通过命令行环境变量覆盖）：
  1. **阶段 1（离线重置）**：先确保全部后端服务进程已完全退出（并确认 `yozora-file.work.media-cleanup.queue` 与 `yozora-file.dlq` 无历史遗留的旧清理消息，尤其是使用 `--keep-files` 时，避免服务启动或重放后误删保留原片），执行 `./backend/scripts/dev-seed/reset-dev-data.sh --yes`。脚本强制校验 `PG_HOST`/`REDIS_HOST` 为本机、Docker 回退仅允许本机 `unix://` daemon 与 `dev_infra_network` 容器、确认无运行中或停机收尾中的 Yozora 进程与监听端口，并前置校验 PG/Redis 鉴权连通后，重置 4 个逻辑库（保留管理员账号与头像引用，旧 `file_objects` 标记为已过宽限期软删待 `yozora-file` 的 `FileCleanupTask` 物理回收，清空 `file_upload_sessions` 且未合并分片依赖 `yozora-file` 启动时在 `auto-init-buckets=true` 下自动配置的私有桶 S3 `AbortIncompleteMultipartUpload` 生命周期规则回收；`yozora_anime` 在单一事务内完成旧 HLS 目录前缀采集、数据重置与清理事件写入 `outbox_events`，待服务启动后经媒体清理链路自动回收公开桶旧 HLS）并安全清理 `yozora:*` 缓存。
  2. **阶段 2（在线灌入与重建）**：启动后端服务与网关后，执行 `./backend/scripts/dev-seed/seed-media.sh`（仅限本机 `GATEWAY_URL`），自动通过 `ffmpeg` 生成占位封面与 5 秒测试视频走正式接口入 RustFS 并触发 HLS 转码，随后触发 ES 全量重建与排行榜刷新（传 `--reindex-only` 可仅触发索引重建）。
- **RabbitMQ 死信队列（DLQ）重放流程**：全服务消费端统一通过公共死信交换机 `yozora.dlx` 将重试耗尽消息路由至 `<service-name>.dlq`（例如 `yozora-file.dlq` 承接媒体清理与转码死信，各消费端均幂等）。若因 RustFS 等下游短暂离线导致清理消息进入 `yozora-file.dlq`，待故障恢复后先在管理台（`http://localhost:15672`）确认死信消息的 `x-first-death-queue`（如 `yozora-file.work.media-cleanup.queue`），再启用 RabbitMQ 原生 Shovel 插件一键重放（仅 `yozora-file.dlq` 全为同类待重放消息时适用；混合死信时建议在管理台按消息逐条重发至对应原队列；URI 须使用具备目标 vhost 权限的账号密码，本地 `dev-infra` 默认用户为 `devadmin`，密码见 `backend/config/application-common-dev.yml`，含特殊字符须 URL 编码）：
  ```bash
  # 1. 在 dev-infra RabbitMQ 容器内一次性启用 Shovel 插件（已启用可跳过）
  docker exec <rabbitmq-container> rabbitmq-plugins enable rabbitmq_shovel rabbitmq_shovel_management
  # 2. 将 yozora-file.dlq 现有消息一次性重放回媒体清理队列，队列排空后自动停止删除 Shovel
  docker exec <rabbitmq-container> rabbitmqctl set_parameter shovel replay-file-media-cleanup \
    '{"src-protocol":"amqp091","src-uri":"amqp://<RABBITMQ_USER>:<RABBITMQ_PASSWORD>@localhost/%2f","src-queue":"yozora-file.dlq","dest-protocol":"amqp091","dest-uri":"amqp://<RABBITMQ_USER>:<RABBITMQ_PASSWORD>@localhost/%2f","dest-queue":"yozora-file.work.media-cleanup.queue","src-delete-after":"queue-length"}'
  # 3. 核验 Shovel 运行状态与队列消息数（确认无 auth 报错且 yozora-file.dlq 已转移清空）
  docker exec <rabbitmq-container> rabbitmqctl shovel_status
  docker exec <rabbitmq-container> rabbitmqctl list_queues name messages
  ```

---

## 6. 持续集成（CI）与 Git 规范

- **GitHub Actions CI**：前后端按目录路径拆分独立工作流（均支持 `push` / `pull_request` 至 `next` 与 `workflow_dispatch` 手动触发，同分支并发任务自动取消旧运行）：
  - 后端（`.github/workflows/ci.yml`）：命中 `backend/**` 或工作流文件时在 `ubuntu-latest` + Temurin JDK 21 环境执行 `./mvnw -B -ntp clean package`，校验全模块编译、轻量单元测试与打包完整性。
  - 前端（`.github/workflows/frontend-ci.yml`）：命中 `frontend/**` 或工作流文件时在 `ubuntu-latest` + Node.js 24 + pnpm 12 环境执行 `pnpm install --frozen-lockfile`、`pnpm typecheck`、`pnpm lint`、`pnpm test` 与 `pnpm build`。
- **分支模型**：采用 GitHub Flow，以 `next` 作为当前长期演进主干（原 `main` 并行保留），主干始终保持可编译打包；按功能或修复从 `next` 切短生命周期分支（`feat/<名称>` / `fix/<名称>`），推送远端向 `next` 发起 PR 并经 CI 与评审合入后清理已完成分支。
- **提交信息格式**：采用 Conventional Commits 英文前缀 + 中文摘要，格式为 `type(scope): 中文简短摘要`（常用类型：`feat`、`fix`、`docs`、`refactor`、`ci`、`chore`、`perf`、`style`，无特定模块范围时可省略 `(scope)`）。
