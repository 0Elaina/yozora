#!/usr/bin/env bash
set -euo pipefail

# 通过正式管理端接口生成并上传开发环境占位封面与 5 秒测试视频（触发真实 FFmpeg HLS 转码）

GATEWAY_URL="${1:?用法: seed-media.sh <gateway_url> <admin_access_token>}"
ACCESS_TOKEN="${2:?用法: seed-media.sh <gateway_url> <admin_access_token>}"

for cmd in ffmpeg curl jq stat; do
    if ! command -v "$cmd" >/dev/null 2>&1; then
        echo "[ERROR] seed-media.sh 缺少依赖命令: ${cmd}" >&2
        exit 1
    fi
done

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "${TMP_DIR}"' EXIT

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

upload_public_cover "900000000000003001" "0x1E293B"
upload_public_cover "900000000000003002" "0x1D4ED8"
upload_public_cover "900000000000003003" "0x4C1D95"
upload_public_cover "900000000000003004" "0x0F766E"
upload_public_cover "900000000000003005" "0x312E81"
upload_and_bind_sample_video "900000000000004001"
