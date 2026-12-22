#!/usr/bin/env bash
set -euo pipefail

# Yozora 开发环境可重置演示数据脚本（仅允许本机开发库使用）

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "${SCRIPT_DIR}/../.." && pwd)"
SQL_DIR="${SCRIPT_DIR}/sql"

AUTO_CONFIRM=false
WITH_MEDIA=false
KEEP_FILES=false
SKIP_API=false

usage() {
    cat <<'EOF'
用法: ./reset-dev-data.sh --yes [选项]

选项:
  --yes          显式确认清空并重置本机 4 个开发逻辑库与 yozora:* 缓存（必填）
  --with-media   后端服务在线时，额外用 ffmpeg 生成测试封面与 5 秒测试视频并走正式接口入 RustFS 与转码
  --keep-files   保留 yozora_file 库数据（不清空 file_objects / file_upload_sessions / file_process_jobs）
  --skip-api     仅重置数据库与 Redis 缓存，不调用网关接口触发媒体上传与 ES 重建
  -h, --help     显示帮助信息

常用环境变量（缺省自动读取本机 backend/config 私有配置）:
  PG_HOST / PG_PORT / PG_USER / PG_PASSWORD / PG_CONTAINER
  REDIS_HOST / REDIS_PORT / REDIS_PASSWORD / REDIS_CONTAINER
  GATEWAY_URL (默认 http://localhost:8080)
  ADMIN_USERNAME / ADMIN_PASSWORD
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --yes) AUTO_CONFIRM=true ;;
        --with-media) WITH_MEDIA=true ;;
        --keep-files) KEEP_FILES=true ;;
        --skip-api) SKIP_API=true ;;
        -h|--help) usage; exit 0 ;;
        *) echo "[ERROR] 未知参数: $1" >&2; usage; exit 1 ;;
    esac
    shift
done

if [[ "${AUTO_CONFIRM}" != "true" ]]; then
    echo "[ERROR] 危险操作防护：该脚本会清空本地开发库业务数据，请显式传入 --yes 确认执行。" >&2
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

COMMON_DEV_YML="${BACKEND_DIR}/config/application-common-dev.yml"
USER_DEV_YML="${BACKEND_DIR}/yozora-user/yozora-user-server/config/application-dev.yml"

PG_HOST="${PG_HOST:-localhost}"
PG_PORT="${PG_PORT:-5432}"
PG_USER="${PG_USER:-postgres}"
PG_PASSWORD="${PG_PASSWORD:-$(read_yaml_value "${COMMON_DEV_YML}" "datasource" "password")}"
REDIS_HOST="${REDIS_HOST:-localhost}"
REDIS_PORT="${REDIS_PORT:-6379}"
REDIS_PASSWORD="${REDIS_PASSWORD:-$(read_yaml_value "${COMMON_DEV_YML}" "redis" "password")}"
GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
ADMIN_USERNAME="${ADMIN_USERNAME:-$(read_yaml_value "${USER_DEV_YML}" "bootstrap-admin" "username")}"
ADMIN_PASSWORD="${ADMIN_PASSWORD:-$(read_yaml_value "${USER_DEV_YML}" "bootstrap-admin" "password")}"
ADMIN_USERNAME="${ADMIN_USERNAME:-admin}"

# 安全护栏：严禁对非本机地址执行破坏性重置
if [[ "${PG_HOST}" != "localhost" && "${PG_HOST}" != "127.0.0.1" ]]; then
    echo "[ERROR] 安全拦截：dev-seed 仅允许针对 localhost / 127.0.0.1 执行，当前 PG_HOST=${PG_HOST}" >&2
    exit 1
fi

detect_container() {
    local pattern="$1"
    docker ps --format '{{.Names}}' 2>/dev/null | grep -Ei "$pattern" | head -n 1 || true
}

run_psql_file() {
    local db="$1"
    local sql_file="$2"
    echo "[INFO] 正在重置数据库 ${db} <- $(basename "${sql_file}")"
    if command -v psql >/dev/null 2>&1; then
        PGPASSWORD="${PG_PASSWORD}" psql -v ON_ERROR_STOP=1 -h "${PG_HOST}" -p "${PG_PORT}" -U "${PG_USER}" -d "${db}" -f "${sql_file}" >/dev/null
    else
        local pg_container="${PG_CONTAINER:-$(detect_container 'postgres|pg')}"
        if [[ -z "${pg_container}" ]]; then
            echo "[ERROR] 未找到本地 psql 或运行中的 PostgreSQL Docker 容器，请通过 PG_CONTAINER 指定。" >&2
            exit 1
        fi
        docker exec -i -e PGPASSWORD="${PG_PASSWORD}" "${pg_container}" \
            psql -v ON_ERROR_STOP=1 -U "${PG_USER}" -d "${db}" < "${sql_file}" >/dev/null
    fi
}

clear_redis_namespace() {
    echo "[INFO] 正在清理 Redis yozora:* 缓存键（不影响共享 Redis 中其他项目数据）"
    local redis_cmd=()
    if command -v redis-cli >/dev/null 2>&1; then
        redis_cmd=(redis-cli -h "${REDIS_HOST}" -p "${REDIS_PORT}")
    else
        local redis_container="${REDIS_CONTAINER:-$(detect_container 'redis')}"
        if [[ -z "${redis_container}" ]]; then
            echo "[WARN] 未找到本地 redis-cli 或运行中的 Redis Docker 容器，跳过缓存清理。" >&2
            return 0
        fi
        redis_cmd=(docker exec -i "${redis_container}" redis-cli)
    fi
    if [[ -n "${REDIS_PASSWORD}" ]]; then
        redis_cmd+=(--no-auth-warning -a "${REDIS_PASSWORD}")
    fi

    local cursor="0"
    local deleted=0
    while true; do
        local output
        output="$("${redis_cmd[@]}" --raw SCAN "${cursor}" MATCH "yozora:*" COUNT 200)"
        cursor="$(printf '%s\n' "${output}" | head -n 1)"
        mapfile -t keys < <(printf '%s\n' "${output}" | tail -n +2 | sed '/^$/d')
        if [[ ${#keys[@]} -gt 0 ]]; then
            "${redis_cmd[@]}" UNLINK "${keys[@]}" >/dev/null
            deleted=$((deleted + ${#keys[@]}))
        fi
        [[ "${cursor}" == "0" ]] && break
    done
    echo "[INFO] Redis 缓存清理完成，共移除 ${deleted} 个 yozora:* 键"
}

if [[ "${KEEP_FILES}" != "true" ]]; then
    run_psql_file "yozora_file" "${SQL_DIR}/04-file.sql"
fi
run_psql_file "yozora_user" "${SQL_DIR}/01-user.sql"
run_psql_file "yozora_anime" "${SQL_DIR}/02-anime.sql"
run_psql_file "yozora_interaction" "${SQL_DIR}/03-interaction.sql"
clear_redis_namespace

if [[ "${SKIP_API}" != "true" ]]; then
    if curl -fsS --max-time 3 "${GATEWAY_URL}/actuator/health" >/dev/null 2>&1; then
        if [[ -z "${ADMIN_PASSWORD}" ]]; then
            echo "[WARN] 未提供 ADMIN_PASSWORD，跳过登录后置媒体灌入与 ES 重建步骤。"
        else
            echo "[INFO] 检测到网关在线，正在登录管理员触发后置同步..."
            cookie_jar="$(mktemp)"
            trap 'rm -f "${cookie_jar}"' EXIT
            login_resp="$(curl -fsS -c "${cookie_jar}" -X POST "${GATEWAY_URL}/api/v1/admin/auth/login" \
                -H "Content-Type: application/json" \
                -d "$(jq -nc --arg u "${ADMIN_USERNAME}" --arg p "${ADMIN_PASSWORD}" \
                    '{username:$u,password:$p,refreshTokenMode:"COOKIE"}')")"
            access_token="$(printf '%s' "${login_resp}" | jq -r '.data.accessToken // empty')"
            if [[ -z "${access_token}" ]]; then
                echo "[ERROR] 管理员登录失败，响应: ${login_resp}" >&2
                exit 1
            fi

            if [[ "${WITH_MEDIA}" == "true" ]]; then
                "${SCRIPT_DIR}/seed-media.sh" "${GATEWAY_URL}" "${access_token}"
            fi

            echo "[INFO] 正在触发 ES 番剧索引全量重建与排行榜缓存刷新..."
            reindex_resp="$(curl -fsS -X POST "${GATEWAY_URL}/api/v1/admin/search/animes/reindex" \
                -H "Authorization: Bearer ${access_token}")"
            echo "[INFO] ES 重建受理响应: $(printf '%s' "${reindex_resp}" | jq -c '{code, message, taskId: .data.taskId}')"
        fi
    else
        echo "[WARN] 网关 ${GATEWAY_URL} 未启动，已跳过媒体上传与 ES 重建；启动服务后可执行管理端全量重建或带 --with-media 重跑。"
    fi
fi

cat <<'EOF'

[OK] Yozora 开发环境演示数据重置完成！
演示普通用户账号（密码均为 Demo@123456）:
  - demo           (ACTIVE，含收藏/历史/弹幕/评价/评论)
  - hoshino        (ACTIVE)
  - akira          (ACTIVE)
  - sora           (ACTIVE，今日注册样本)
  - banned_user    (BANNED，治理样本)
  - disabled_user  (DISABLED，治理样本)
EOF
