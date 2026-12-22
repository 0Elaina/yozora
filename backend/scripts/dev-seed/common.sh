#!/usr/bin/env bash
# dev-seed 两阶段脚本共享公共函数（加载本地 .env.local、依赖检查与本机目标校验）

load_dev_seed_env() {
    local seed_dir="$1"
    local env_file="${seed_dir}/.env.local"
    if [[ -f "${env_file}" ]]; then
        # shellcheck disable=SC1090
        source "${env_file}"
    fi
}

require_commands() {
    local cmd
    for cmd in "$@"; do
        if ! command -v "${cmd}" >/dev/null 2>&1; then
            echo "[ERROR] 缺少必要依赖命令: ${cmd}" >&2
            exit 1
        fi
    done
}

assert_local_host() {
    local label="$1"
    local host="$2"
    if [[ "${host}" != "localhost" && "${host}" != "127.0.0.1" ]]; then
        echo "[ERROR] 安全拦截：${label} 仅允许指向 localhost / 127.0.0.1，当前值=${host}" >&2
        exit 1
    fi
}
