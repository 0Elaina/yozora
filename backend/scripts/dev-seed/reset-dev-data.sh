#!/usr/bin/env bash
set -euo pipefail

# Yozora 开发环境离线重置演示数据脚本（阶段 1：停服后重置 4 个本地开发库与 Redis 缓存）
# 重置完成并重新启动后端服务后，可执行 ./seed-media.sh 进行在线媒体灌入与 ES 重建。

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "${SCRIPT_DIR}/../.." && pwd)"
SQL_DIR="${SCRIPT_DIR}/sql"

AUTO_CONFIRM=false
KEEP_FILES=false

usage() {
    cat <<'EOF'
用法: ./reset-dev-data.sh --yes [选项]

说明:
  本脚本为【阶段 1：离线数据重置】，要求先停止全部后端服务（8080~8085）再执行，
  避免破坏运行中的转码、搜索重建及分布式锁。重置完成后启动后端服务，再运行
  ./seed-media.sh 完成封面/测试视频上传与 ES 索引重建。

选项:
  --yes          显式确认重置本机 4 个开发逻辑库与 Redis yozora:* 缓存（必填）
  --keep-files   保留 yozora_file 库现有记录，不标记旧文件/转码任务进入自动回收
  -h, --help     显示帮助信息

常用环境变量（缺省自动读取本机 backend/config 私有配置）:
  PG_HOST / PG_PORT / PG_USER / PG_PASSWORD / PG_CONTAINER
  REDIS_HOST / REDIS_PORT / REDIS_PASSWORD / REDIS_CONTAINER
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --yes) AUTO_CONFIRM=true ;;
        --keep-files) KEEP_FILES=true ;;
        -h|--help) usage; exit 0 ;;
        *) echo "[ERROR] 未知参数: $1" >&2; usage; exit 1 ;;
    esac
    shift
done

if [[ "${AUTO_CONFIRM}" != "true" ]]; then
    echo "[ERROR] 危险操作防护：该脚本会重置本地开发库业务数据与缓存，请显式传入 --yes 确认执行。" >&2
    exit 1
fi

read_yaml_value() {
    local file="$1"
    local section="$2"
    local key="$3"
    [[ -f "$file" ]] || return 0
    awk -v sec="$section" -v k="$key" '
        /^[[:space:]]*#/ || /^[[:space:]]*$/ { next }
        {
            match($0, /^[[:space:]]*/)
            indent = RLENGTH
        }
        in_sec && indent <= sec_indent { in_sec=0 }
        !in_sec && $0 ~ "^[[:space:]]*" sec ":[[:space:]]*$" {
            in_sec=1
            sec_indent=indent
            next
        }
        in_sec && $0 ~ "^[[:space:]]*" k ":[[:space:]]*" {
            sub("^[[:space:]]*" k ":[[:space:]]*", "")
            sub(/[[:space:]]+#.*$/, "")
            gsub(/^[[:space:]]+|[[:space:]]+$/, "")
            gsub(/^["'\'']|["'\'']$/, "")
            print
            exit
        }
    ' "$file"
}

assert_local_host() {
    local label="$1"
    local host="$2"
    if [[ "${host}" != "localhost" && "${host}" != "127.0.0.1" ]]; then
        echo "[ERROR] 安全拦截：${label} 仅允许指向 localhost / 127.0.0.1，当前值=${host}" >&2
        exit 1
    fi
}

assert_services_stopped() {
    local ports=(8080 8081 8082 8083 8084 8085)
    local active_ports=()
    local port
    for port in "${ports[@]}"; do
        if python3 -c "import socket, sys; s=socket.socket(); s.settimeout(0.3); sys.exit(0 if s.connect_ex(('127.0.0.1', int(sys.argv[1]))) == 0 else 1)" "${port}" 2>/dev/null; then
            active_ports+=("${port}")
        fi
    done
    if [[ ${#active_ports[@]} -gt 0 ]]; then
        echo "[ERROR] 检测到本地后端服务仍在运行（端口: ${active_ports[*]}）。" >&2
        echo "[ERROR] 为避免破坏在途任务与分布式锁，请先停止全部后端服务后再执行离线重置。" >&2
        exit 1
    fi
}

detect_unique_container() {
    local label="$1"
    local explicit_name="$2"
    local pattern="$3"
    if [[ -n "${explicit_name}" ]]; then
        if ! docker inspect --format '{{.State.Running}}' "${explicit_name}" 2>/dev/null | grep -qx "true"; then
            echo "[ERROR] 指定的 ${label} 容器未运行或不存在: ${explicit_name}" >&2
            exit 1
        fi
        printf '%s' "${explicit_name}"
        return 0
    fi
    mapfile -t matches < <(docker ps --format '{{.Names}}' 2>/dev/null | grep -Ei "${pattern}" || true)
    if [[ ${#matches[@]} -eq 0 ]]; then
        echo "[ERROR] 未找到运行中的本机 ${label} 容器，请安装客户端或显式指定对应 *_CONTAINER 环境变量。" >&2
        exit 1
    fi
    if [[ ${#matches[@]} -gt 1 ]]; then
        echo "[ERROR] 检测到多个候选 ${label} 容器（${matches[*]}），为防误操作请显式指定对应 *_CONTAINER 环境变量。" >&2
        exit 1
    fi
    printf '%s' "${matches[0]}"
}

COMMON_DEV_YML="${BACKEND_DIR}/config/application-common-dev.yml"
PG_HOST="${PG_HOST:-localhost}"
PG_PORT="${PG_PORT:-5432}"
PG_USER="${PG_USER:-postgres}"
PG_PASSWORD="${PG_PASSWORD:-$(read_yaml_value "${COMMON_DEV_YML}" "datasource" "password")}"
REDIS_HOST="${REDIS_HOST:-localhost}"
REDIS_PORT="${REDIS_PORT:-6379}"
REDIS_PASSWORD="${REDIS_PASSWORD:-$(read_yaml_value "${COMMON_DEV_YML}" "redis" "password")}"

# 1. 全量本地环境与停服安全前置校验
assert_local_host "PG_HOST" "${PG_HOST}"
assert_local_host "REDIS_HOST" "${REDIS_HOST}"
assert_services_stopped

# 2. 解析并锁定 PostgreSQL 与 Redis 客户端命令
PG_EXEC_MODE=""
PG_RESOLVED_CONTAINER=""
if command -v psql >/dev/null 2>&1; then
    PG_EXEC_MODE="local"
else
    PG_EXEC_MODE="docker"
    PG_RESOLVED_CONTAINER="$(detect_unique_container "PostgreSQL" "${PG_CONTAINER:-}" '(^|[-_])(postgres|postgresql|pg)($|[-_])')"
    echo "[INFO] 使用本地开发容器 PostgreSQL: ${PG_RESOLVED_CONTAINER}"
fi

REDIS_CMD=()
if command -v redis-cli >/dev/null 2>&1; then
    REDIS_CMD=(redis-cli -e -h "${REDIS_HOST}" -p "${REDIS_PORT}")
else
    REDIS_RESOLVED_CONTAINER="$(detect_unique_container "Redis" "${REDIS_CONTAINER:-}" '(^|[-_])redis($|[-_])')"
    echo "[INFO] 使用本地开发容器 Redis: ${REDIS_RESOLVED_CONTAINER}"
    REDIS_CMD=(docker exec -i "${REDIS_RESOLVED_CONTAINER}" redis-cli -e)
fi
if [[ -n "${REDIS_PASSWORD}" ]]; then
    REDIS_CMD+=(--no-auth-warning -a "${REDIS_PASSWORD}")
fi

run_psql_query() {
    local db="$1"
    local sql="$2"
    if [[ "${PG_EXEC_MODE}" == "local" ]]; then
        PGPASSWORD="${PG_PASSWORD}" psql -v ON_ERROR_STOP=1 -tA -h "${PG_HOST}" -p "${PG_PORT}" -U "${PG_USER}" -d "${db}" -c "${sql}"
    else
        docker exec -i -e PGPASSWORD="${PG_PASSWORD}" "${PG_RESOLVED_CONTAINER}" \
            psql -v ON_ERROR_STOP=1 -tA -U "${PG_USER}" -d "${db}" -c "${sql}"
    fi
}

run_psql_file() {
    local db="$1"
    local sql_file="$2"
    shift 2
    echo "[INFO] 正在重置数据库 ${db} <- $(basename "${sql_file}")"
    if [[ "${PG_EXEC_MODE}" == "local" ]]; then
        PGPASSWORD="${PG_PASSWORD}" psql -v ON_ERROR_STOP=1 "$@" -h "${PG_HOST}" -p "${PG_PORT}" -U "${PG_USER}" -d "${db}" -f "${sql_file}" >/dev/null
    else
        docker exec -i -e PGPASSWORD="${PG_PASSWORD}" "${PG_RESOLVED_CONTAINER}" \
            psql -v ON_ERROR_STOP=1 "$@" -U "${PG_USER}" -d "${db}" < "${sql_file}" >/dev/null
    fi
}

# 3. 任何破坏性写入前，先完成全部数据库与 Redis 的连通与鉴权检查
echo "[INFO] 正在执行 PostgreSQL 与 Redis 连通及鉴权前置检查..."
for db in yozora_user yozora_anime yozora_interaction yozora_file; do
    run_psql_query "${db}" "SELECT 1" >/dev/null
done
redis_pong="$("${REDIS_CMD[@]}" PING)"
if [[ "${redis_pong}" != "PONG" ]]; then
    echo "[ERROR] Redis 连通性校验失败，期望 PONG，实际返回: ${redis_pong}" >&2
    exit 1
fi

# 4. 读取保留管理员引用的头像文件 ID（如有），防止回收时误伤管理员头像
admin_avatar_ids="$(run_psql_query "yozora_user" \
    "SELECT COALESCE(string_agg(avatar_file_id::text, ','), '0') FROM user_accounts WHERE account_type = 'ADMIN' AND avatar_file_id IS NOT NULL")"
admin_avatar_ids="${admin_avatar_ids:-0}"
if [[ ! "${admin_avatar_ids}" =~ ^[0-9]+(,[0-9]+)*$ ]]; then
    echo "[ERROR] 管理员头像文件 ID 列表格式异常: ${admin_avatar_ids}" >&2
    exit 1
fi

# 5. 执行 4 个逻辑库重置（yozora_file 走既有回收状态机，确保 RustFS 资产受控回收）
if [[ "${KEEP_FILES}" != "true" ]]; then
    run_psql_file "yozora_file" "${SQL_DIR}/04-file.sql" -v "admin_avatar_ids=${admin_avatar_ids}"
fi
run_psql_file "yozora_user" "${SQL_DIR}/01-user.sql"
run_psql_file "yozora_anime" "${SQL_DIR}/02-anime.sql"
run_psql_file "yozora_interaction" "${SQL_DIR}/03-interaction.sql"

# 6. 使用 redis-cli -e --scan 清理 yozora:* 缓存键，出错立即终止
echo "[INFO] 正在清理 Redis yozora:* 缓存键（不影响共享 Redis 中其他项目数据）..."
mapfile -t keys < <("${REDIS_CMD[@]}" --raw --scan --pattern "yozora:*")
deleted=0
if [[ ${#keys[@]} -gt 0 ]]; then
    batch_size=200
    for ((i = 0; i < ${#keys[@]}; i += batch_size)); do
        batch=("${keys[@]:i:batch_size}")
        "${REDIS_CMD[@]}" UNLINK "${batch[@]}" >/dev/null
        deleted=$((deleted + ${#batch[@]}))
    done
fi
echo "[INFO] Redis 缓存清理完成，共移除 ${deleted} 个 yozora:* 键"

cat <<'EOF'

[OK] 阶段 1（离线数据重置）完成！
演示普通用户账号（密码均为 Demo@123456）:
  - demo           (ACTIVE，含收藏/历史/弹幕/评价/评论)
  - hoshino        (ACTIVE)
  - akira          (ACTIVE)
  - sora           (ACTIVE，今日注册样本)
  - banned_user    (BANNED，治理样本)
  - disabled_user  (DISABLED，治理样本)

下一步（阶段 2：在线媒体灌入与索引重建）:
  1. 启动后端微服务与网关（yozora-file 启动后会自动物理回收旧演示文件与转码产物）
  2. 执行 ./backend/scripts/dev-seed/seed-media.sh（或 --reindex-only 仅重建 ES 索引与排行榜）
EOF
