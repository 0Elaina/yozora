#!/usr/bin/env bash
set -euo pipefail

# Yozora 开发环境离线重置演示数据脚本（阶段 1：确认全部后端进程退出后重置 4 库与 Redis 缓存）
# 重置完成并重新启动后端服务后，可执行 ./seed-media.sh 进行在线媒体灌入与 ES 重建。

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SQL_DIR="${SCRIPT_DIR}/sql"

# shellcheck source=common.sh
source "${SCRIPT_DIR}/common.sh"

AUTO_CONFIRM=false
KEEP_FILES=false

usage() {
    cat <<'EOF'
用法: ./reset-dev-data.sh --yes [选项]

说明:
  本脚本为【阶段 1：离线数据重置】，要求先确保全部后端服务进程已完全退出（含优雅停机完成）再执行，
  避免破坏运行中的转码、搜索重建及分布式锁。重置完成后启动后端服务，再运行
  ./seed-media.sh 完成封面/测试视频上传与 ES 索引重建。

选项:
  --yes          显式确认重置本机 4 个开发逻辑库与 Redis yozora:* 缓存（必填）
  --keep-files   保留 yozora_file 库现有记录，不触发旧文件与公开桶 HLS 目录回收
  -h, --help     显示帮助信息

凭证来源（优先级：命令行环境变量 > .env.local，参考 .env.example）:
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

load_dev_seed_env "${SCRIPT_DIR}"
require_commands ps python3 mktemp

PG_HOST="${PG_HOST:-localhost}"
PG_PORT="${PG_PORT:-5432}"
PG_USER="${PG_USER:-postgres}"
PG_PASSWORD="${PG_PASSWORD:-}"
REDIS_HOST="${REDIS_HOST:-localhost}"
REDIS_PORT="${REDIS_PORT:-6379}"
REDIS_PASSWORD="${REDIS_PASSWORD:-}"

assert_services_stopped() {
    # 1. 进程级检查：确保没有任何处于运行中或优雅停机收尾中的 Yozora 后端 JVM 进程
    local running_procs
    running_procs="$(ps -eo pid=,comm=,args= | awk '
        $2 == "java" && ($0 ~ /com\.nep\.yozora\./ || $0 ~ /yozora-(gateway|user|anime|file|interaction|search)/) {
            print "  PID=" $1 " " $0
        }
    ')"
    if [[ -n "${running_procs}" ]]; then
        echo "[ERROR] 检测到本地 Yozora 后端 Java 进程尚未完全退出（可能仍在优雅停机收尾中）：" >&2
        printf '%s\n' "${running_procs}" >&2
        echo "[ERROR] 请等待全部后端服务进程彻底退出后再执行离线重置。" >&2
        exit 1
    fi

    # 2. 端口级复核：防止容器或非 java 启动方式仍占用后端服务端口
    local active_ports
    active_ports="$(python3 - <<'PY'
import socket

active = []
for port in (8080, 8081, 8082, 8083, 8084, 8085):
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.settimeout(0.3)
        if s.connect_ex(("127.0.0.1", port)) == 0:
            active.append(str(port))
print(" ".join(active))
PY
)"
    if [[ -n "${active_ports}" ]]; then
        echo "[ERROR] 检测到本地后端服务端口仍在监听（${active_ports}），请先停止全部后端服务。" >&2
        exit 1
    fi
}

assert_local_docker_daemon() {
    require_commands docker
    if [[ -n "${DOCKER_HOST:-}" && "${DOCKER_HOST}" != unix://* ]]; then
        echo "[ERROR] 安全拦截：Docker 回退模式仅允许本地 unix:// daemon，当前 DOCKER_HOST=${DOCKER_HOST}" >&2
        exit 1
    fi
    local endpoint
    endpoint="$(docker context inspect --format '{{.Endpoints.docker.Host}}')"
    if [[ -z "${endpoint}" || "${endpoint}" != unix://* ]]; then
        echo "[ERROR] 安全拦截：当前 Docker context 指向非本地 daemon（${endpoint:-unknown}），拒绝执行容器回退重置。" >&2
        exit 1
    fi
}

assert_dev_infra_container() {
    local container="$1"
    local networks
    networks="$(docker inspect --format '{{range $k, $v := .NetworkSettings.Networks}}{{$k}} {{end}}' "${container}")"
    if [[ " ${networks} " != *" dev_infra_network "* ]]; then
        echo "[ERROR] 安全拦截：容器 ${container} 未接入本机 dev_infra_network（当前网络: ${networks:-none}），拒绝操作。" >&2
        exit 1
    fi
}

detect_unique_container() {
    local label="$1"
    local explicit_name="$2"
    local pattern="$3"
    assert_local_docker_daemon
    if [[ -n "${explicit_name}" ]]; then
        if ! docker inspect --format '{{.State.Running}}' "${explicit_name}" 2>/dev/null | grep -qx "true"; then
            echo "[ERROR] 指定的 ${label} 容器未运行或不存在: ${explicit_name}" >&2
            exit 1
        fi
        assert_dev_infra_container "${explicit_name}"
        printf '%s' "${explicit_name}"
        return 0
    fi
    mapfile -t matches < <(docker ps --filter "network=dev_infra_network" --format '{{.Names}}' | grep -Ei "${pattern}" || true)
    if [[ ${#matches[@]} -eq 0 ]]; then
        echo "[ERROR] 未在 dev_infra_network 中找到运行中的本机 ${label} 容器，请安装客户端或显式指定对应 *_CONTAINER。" >&2
        exit 1
    fi
    if [[ ${#matches[@]} -gt 1 ]]; then
        echo "[ERROR] 在 dev_infra_network 中检测到多个候选 ${label} 容器（${matches[*]}），请显式指定对应 *_CONTAINER。" >&2
        exit 1
    fi
    printf '%s' "${matches[0]}"
}

# 1. 全量本地环境与彻底停服安全前置校验
assert_local_host "PG_HOST" "${PG_HOST}"
assert_local_host "REDIS_HOST" "${REDIS_HOST}"
assert_services_stopped

# 2. 解析并锁定本地 PostgreSQL 与 Redis 客户端命令
PG_EXEC_MODE=""
PG_RESOLVED_CONTAINER=""
if command -v psql >/dev/null 2>&1; then
    PG_EXEC_MODE="local"
else
    PG_EXEC_MODE="docker"
    PG_RESOLVED_CONTAINER="$(detect_unique_container "PostgreSQL" "${PG_CONTAINER:-}" '(^|[-_])(postgres|postgresql|pg)($|[-_])')"
    echo "[INFO] 使用本机 dev_infra_network PostgreSQL 容器: ${PG_RESOLVED_CONTAINER}"
fi

REDIS_CMD=()
if command -v redis-cli >/dev/null 2>&1; then
    REDIS_CMD=(redis-cli -e -h "${REDIS_HOST}" -p "${REDIS_PORT}")
else
    REDIS_RESOLVED_CONTAINER="$(detect_unique_container "Redis" "${REDIS_CONTAINER:-}" '(^|[-_])redis($|[-_])')"
    echo "[INFO] 使用本机 dev_infra_network Redis 容器: ${REDIS_RESOLVED_CONTAINER}"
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

# 5. 重置前收集旧 HLS 目录前缀（含尚未投递的待清理 Outbox 前缀），防止清空 episode_videos 后公开桶残留旧 HLS
old_hls_prefixes=""
if [[ "${KEEP_FILES}" != "true" ]]; then
    old_hls_prefixes="$(run_psql_query "yozora_anime" "
        SELECT DISTINCT prefix
        FROM (
            SELECT output_prefix AS prefix
            FROM episode_videos
            WHERE output_prefix ~ '^hls/[A-Za-z0-9/_-]+/$'
              AND output_prefix NOT LIKE '%..%'
            UNION
            SELECT elem AS prefix
            FROM outbox_events,
                 LATERAL jsonb_array_elements_text(COALESCE(payload->'publicPrefixes', '[]'::jsonb)) AS elem
            WHERE event_type = 'MEDIA_CLEANUP_REQUESTED'
              AND status = 'PENDING'
              AND elem ~ '^hls/[A-Za-z0-9/_-]+/$'
              AND elem NOT LIKE '%..%'
        ) t
        ORDER BY prefix
    ")"
fi

# 6. 执行 4 个逻辑库重置（yozora_file 软删旧资产由 FileCleanupTask 物理回收，未完成分片由私有桶 S3 生命周期自动中止）
if [[ "${KEEP_FILES}" != "true" ]]; then
    run_psql_file "yozora_file" "${SQL_DIR}/04-file.sql" -v "admin_avatar_ids=${admin_avatar_ids}"
fi
run_psql_file "yozora_user" "${SQL_DIR}/01-user.sql"
run_psql_file "yozora_anime" "${SQL_DIR}/02-anime.sql"
run_psql_file "yozora_interaction" "${SQL_DIR}/03-interaction.sql"

# 7. 将重置前收集的旧 HLS 目录写入 yozora_anime.outbox_events，交由既有 Outbox 媒体清理链路异步回收
if [[ "${KEEP_FILES}" != "true" && -n "${old_hls_prefixes}" ]]; then
    hls_cleanup_payload="$(python3 - "${old_hls_prefixes}" <<'PY'
import datetime
import json
import re
import sys

raw = sys.argv[1]
prefixes = [line.strip() for line in raw.splitlines() if line.strip()]
pattern = re.compile(r"^hls/[A-Za-z0-9/_-]+/$")
valid = []
for p in prefixes:
    if pattern.match(p) and ".." not in p:
        valid.append(p)
if not valid:
    sys.exit(0)
payload = {
    "fileIds": [],
    "publicPrefixes": valid,
    "requestedAt": datetime.datetime.now(datetime.timezone.utc).isoformat().replace("+00:00", "Z"),
}
print(json.dumps(payload, ensure_ascii=False))
PY
)"
    if [[ -n "${hls_cleanup_payload}" ]]; then
        prefix_count="$(printf '%s\n' "${old_hls_prefixes}" | grep -c .)"
        run_psql_query "yozora_anime" "
            INSERT INTO outbox_events (
                id, exchange, routing_key, event_type, payload, status, retry_count, next_retry_at, created_at
            ) VALUES (
                900000000000099001,
                'yozora.file.work',
                'file.work.media-cleanup',
                'MEDIA_CLEANUP_REQUESTED',
                '${hls_cleanup_payload}'::jsonb,
                'PENDING',
                0,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
        " >/dev/null
        echo "[INFO] 已将 ${prefix_count} 个旧 HLS 产物目录写入 yozora_anime.outbox_events，待服务启动后自动回收"
    fi
fi

# 8. 显式捕获 redis-cli --scan 退出状态，避免进程替换吞掉扫描错误
echo "[INFO] 正在清理 Redis yozora:* 缓存键（不影响共享 Redis 中其他项目数据）..."
keys_tmp="$(mktemp)"
trap 'rm -f "${keys_tmp}"' EXIT
"${REDIS_CMD[@]}" --raw --scan --pattern "yozora:*" > "${keys_tmp}"
mapfile -t keys < "${keys_tmp}"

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
  1. 启动后端微服务与网关（yozora-file 启动后将通过 FileCleanupTask 物理回收旧原片/图片，yozora-anime Outbox 将触发清理旧 HLS 目录，未合并分片由私有桶 S3 生命周期自动中止）
  2. 执行 ./backend/scripts/dev-seed/seed-media.sh（或 --reindex-only 仅重建 ES 索引与排行榜）
EOF
