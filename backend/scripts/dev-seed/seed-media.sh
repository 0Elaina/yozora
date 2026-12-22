#!/usr/bin/env bash
set -euo pipefail

# Yozora 开发环境在线媒体灌入与 ES 重建脚本（阶段 2：全部后端服务启动后执行）
# 通过正式管理端接口生成并上传占位封面与 5 秒测试视频（触发真实 FFmpeg HLS 转码），
# 最后触发 ES 全量重建与排行榜缓存刷新。

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "${SCRIPT_DIR}/../.." && pwd)"

REINDEX_ONLY=false

usage() {
    cat <<'EOF'
用法: ./seed-media.sh [选项]

说明:
  本脚本为【阶段 2：在线媒体灌入与索引重建】，在全部后端服务及网关启动后执行。
  仅允许操作指向 localhost / 127.0.0.1 的本地网关。

选项:
  --reindex-only  跳过测试封面与视频上传，仅登录管理员触发 ES 全量重建与排行榜刷新
  -h, --help      显示帮助信息

常用环境变量（缺省自动读取本机 yozora-user/config/application-dev.yml）:
  GATEWAY_URL (默认 http://localhost:8080)
  ADMIN_USERNAME / ADMIN_PASSWORD
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --reindex-only) REINDEX_ONLY=true ;;
        -h|--help) usage; exit 0 ;;
        *) echo "[ERROR] 未知参数: $1" >&2; usage; exit 1 ;;
    esac
    shift
done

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

USER_DEV_YML="${BACKEND_DIR}/yozora-user/yozora-user-server/config/application-dev.yml"
GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
GATEWAY_URL="${GATEWAY_URL%/}"
ADMIN_USERNAME="${ADMIN_USERNAME:-$(read_yaml_value "${USER_DEV_YML}" "bootstrap-admin" "username")}"
ADMIN_PASSWORD="${ADMIN_PASSWORD:-$(read_yaml_value "${USER_DEV_YML}" "bootstrap-admin" "password")}"
ADMIN_USERNAME="${ADMIN_USERNAME:-admin}"

# 安全护栏：校验 GATEWAY_URL 仅允许指向本机回环地址，防止向远程环境发送管理员凭证与写入
gateway_host="$(python3 -c 'import sys, urllib.parse; u = urllib.parse.urlparse(sys.argv[1]); print(u.hostname or "")' "${GATEWAY_URL}")"
if [[ "${gateway_host}" != "localhost" && "${gateway_host}" != "127.0.0.1" ]]; then
    echo "[ERROR] 安全拦截：seed-media.sh 仅允许指向 localhost / 127.0.0.1，当前 GATEWAY_URL=${GATEWAY_URL}" >&2
    exit 1
fi

required_cmds=(curl jq python3)
if [[ "${REINDEX_ONLY}" != "true" ]]; then
    required_cmds+=(ffmpeg stat)
fi
for cmd in "${required_cmds[@]}"; do
    if ! command -v "${cmd}" >/dev/null 2>&1; then
        echo "[ERROR] seed-media.sh 缺少依赖命令: ${cmd}" >&2
        exit 1
    fi
done

if [[ -z "${ADMIN_PASSWORD}" ]]; then
    echo "[ERROR] 未读取到管理员密码，请通过 ADMIN_PASSWORD 环境变量指定。" >&2
    exit 1
fi

if ! curl -fsS --max-time 3 "${GATEWAY_URL}/actuator/health" >/dev/null 2>&1; then
    echo "[ERROR] 本地网关 ${GATEWAY_URL} 不可达，请先启动全部后端微服务与网关后再执行。" >&2
    exit 1
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "${TMP_DIR}"' EXIT

echo "[INFO] 正在登录本地管理端账号 ${ADMIN_USERNAME}..."
login_resp="$(curl -fsS -c "${TMP_DIR}/admin.cookies" -X POST "${GATEWAY_URL}/api/v1/admin/auth/login" \
    -H "Content-Type: application/json" \
    -d "$(jq -nc --arg u "${ADMIN_USERNAME}" --arg p "${ADMIN_PASSWORD}" \
        '{username:$u,password:$p,refreshTokenMode:"COOKIE"}')")"
ACCESS_TOKEN="$(printf '%s' "${login_resp}" | jq -r '.data.accessToken // empty')"
if [[ -z "${ACCESS_TOKEN}" ]]; then
    echo "[ERROR] 管理员登录失败，响应: ${login_resp}" >&2
    exit 1
fi

upload_public_cover() {
    local anime_id="$1"
    local hex_color="$2"
    local filename="seed-cover-${anime_id}.png"
    local filepath="${TMP_DIR}/${filename}"

    ffmpeg -hide_banner -loglevel error -y \
        -f lavfi -i "color=c=${hex_color}:s=600x840:d=1" \
        -frames:v 1 "${filepath}"

    local size
    size="$(stat -c%s "${filepath}")"

    local presign_resp file_id upload_url
    presign_resp="$(curl -fsS -X POST "${GATEWAY_URL}/api/v1/admin/files/uploads/presign" \
        -H "Authorization: Bearer ${ACCESS_TOKEN}" \
        -H "Content-Type: application/json" \
        -d "$(jq -nc --arg name "${filename}" --argjson size "${size}" \
            '{originalName:$name,contentType:"image/png",fileSize:$size,visibility:"PUBLIC"}')")"
    file_id="$(printf '%s' "${presign_resp}" | jq -r '.data.fileId')"
    upload_url="$(printf '%s' "${presign_resp}" | jq -r '.data.uploadUrl')"

    curl -fsS -X PUT "${upload_url}" -H "Content-Type: image/png" --data-binary "@${filepath}" >/dev/null

    curl -fsS -X POST "${GATEWAY_URL}/api/v1/admin/files/uploads/${file_id}/complete" \
        -H "Authorization: Bearer ${ACCESS_TOKEN}" >/dev/null

    local detail_resp update_payload
    detail_resp="$(curl -fsS "${GATEWAY_URL}/api/v1/admin/animes/${anime_id}" \
        -H "Authorization: Bearer ${ACCESS_TOKEN}")"
    update_payload="$(printf '%s' "${detail_resp}" | jq -c --arg cid "${file_id}" '
        .data | {
            title,
            originalTitle,
            aliases,
            summary,
            categoryId: .category.id,
            tagIds: [(.tags // [])[] | .id],
            coverFileId: $cid,
            bannerFileId,
            studio,
            region,
            releaseDate,
            releaseYear,
            releaseSeason,
            broadcastWeekday,
            totalEpisodes,
            broadcastStatus
        }')"

    curl -fsS -X PUT "${GATEWAY_URL}/api/v1/admin/animes/${anime_id}" \
        -H "Authorization: Bearer ${ACCESS_TOKEN}" \
        -H "Content-Type: application/json" \
        -d "${update_payload}" >/dev/null

    echo "[INFO] 已为演示番剧 ${anime_id} 绑定占位封面 fileId=${file_id}"
}

upload_and_bind_sample_video() {
    local episode_id="$1"
    local filename="seed-sample-${episode_id}.mp4"
    local filepath="${TMP_DIR}/${filename}"

    ffmpeg -hide_banner -loglevel error -y \
        -f lavfi -i "smptebars=size=1280x720:rate=24:duration=5" \
        -f lavfi -i "sine=frequency=440:duration=5" \
        -c:v libx264 -pix_fmt yuv420p -c:a aac -shortest "${filepath}"

    local size
    size="$(stat -c%s "${filepath}")"

    local init_resp session_id
    init_resp="$(curl -fsS -X POST "${GATEWAY_URL}/api/v1/admin/files/multipart/init" \
        -H "Authorization: Bearer ${ACCESS_TOKEN}" \
        -H "Content-Type: application/json" \
        -d "$(jq -nc --arg name "${filename}" --argjson size "${size}" \
            '{originalName:$name,contentType:"video/mp4",fileSize:$size}')")"
    session_id="$(printf '%s' "${init_resp}" | jq -r '.data.sessionId')"

    local part_resp part_url
    part_resp="$(curl -fsS -X POST "${GATEWAY_URL}/api/v1/admin/files/multipart/${session_id}/parts/presign" \
        -H "Authorization: Bearer ${ACCESS_TOKEN}" \
        -H "Content-Type: application/json" \
        -d '{"partNumbers":[1]}')"
    part_url="$(printf '%s' "${part_resp}" | jq -r '.data[0].uploadUrl')"

    local headers_file="${TMP_DIR}/part1.headers"
    curl -fsS -D "${headers_file}" -X PUT "${part_url}" --data-binary "@${filepath}" >/dev/null
    local etag
    etag="$(grep -i '^etag:' "${headers_file}" | head -n 1 | sed -E 's/^[Ee][Tt][Aa][Gg]:[[:space:]]*//; s/\r$//')"

    local complete_resp file_id
    complete_resp="$(curl -fsS -X POST "${GATEWAY_URL}/api/v1/admin/files/multipart/${session_id}/complete" \
        -H "Authorization: Bearer ${ACCESS_TOKEN}" \
        -H "Content-Type: application/json" \
        -d "$(jq -nc --arg etag "${etag}" '{parts:[{partNumber:1,etag:$etag}]}')")"
    file_id="$(printf '%s' "${complete_resp}" | jq -r '.data.id')"

    local bind_resp
    bind_resp="$(curl -fsS -X POST "${GATEWAY_URL}/api/v1/admin/episodes/${episode_id}/videos" \
        -H "Authorization: Bearer ${ACCESS_TOKEN}" \
        -H "Content-Type: application/json" \
        -d "$(jq -nc --arg fid "${file_id}" '{sourceFileId:$fid}')")"

    echo "[INFO] 已为演示分集 ${episode_id} 绑定测试视频并触发异步转码: $(printf '%s' "${bind_resp}" | jq -c '.data')"
}

if [[ "${REINDEX_ONLY}" != "true" ]]; then
    upload_public_cover "900000000000003001" "0x1E293B"
    upload_public_cover "900000000000003002" "0x1D4ED8"
    upload_public_cover "900000000000003003" "0x4C1D95"
    upload_public_cover "900000000000003004" "0x0F766E"
    upload_public_cover "900000000000003005" "0x312E81"
    upload_and_bind_sample_video "900000000000004001"
fi

echo "[INFO] 正在触发 ES 番剧索引全量重建与排行榜缓存刷新..."
reindex_resp="$(curl -fsS -X POST "${GATEWAY_URL}/api/v1/admin/search/animes/reindex" \
    -H "Authorization: Bearer ${ACCESS_TOKEN}")"
echo "[OK] 阶段 2（在线灌入与索引重建）完成: $(printf '%s' "${reindex_resp}" | jq -c '{code, message, taskId: .data.taskId}')"
