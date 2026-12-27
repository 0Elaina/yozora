#!/usr/bin/env bash
# Yozora 全栈本地一键启停脚本（复用 backend/scripts/dev.sh + frontend pnpm dev）
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_SCRIPT="${ROOT_DIR}/backend/scripts/dev.sh"

usage() {
  cat <<'EOF'
用法: ./dev.sh [命令] [选项]

命令:
  up [--build]       一键启动 6 个后端服务并前台运行双端前端（默认命令；Ctrl+C 自动全栈优雅停机）
  down               优雅停止全部托管的后端服务
  restart [--build]  重启后端后前台运行双端前端
  clean              清理全部后端模块构建产物（需先停服）
  status             查看后端服务运行与健康状态

提示:
  - 若只想后端常驻、单独折腾前端，可直接分开运行:
      ./backend/scripts/dev.sh up
      cd frontend && pnpm dev
EOF
}

run_fullstack() {
  local backend_cmd="$1"
  shift
  local build_args=()
  while [[ $# -gt 0 ]]; do
    case "$1" in
      --build|-b) build_args+=("--build") ;;
      -h|--help) usage; exit 0 ;;
      *)
        echo "[ERROR] 未知参数: $1" >&2
        usage >&2
        exit 1
        ;;
    esac
    shift
  done

  "${BACKEND_SCRIPT}" "${backend_cmd}" "${build_args[@]}"

  echo ""
  echo "============================================================"
  echo "  Yozora 全栈开发环境已就绪（按 Ctrl+C 一键优雅停止全部服务）"
  echo "  - 用户端:   http://web.localhost:5173"
  echo "  - 管理端:   http://admin.localhost:5174"
  echo "  - 聚合文档: http://localhost:8080/swagger-ui.html"
  echo "============================================================"
  echo ""

  local cleaned="false"
  local frontend_pid=""

  cleanup() {
    if [[ "${cleaned}" == "true" ]]; then
      return
    fi
    cleaned="true"
    echo ""
    echo "[INFO] 正在停止前端与后端全部服务..."
    if [[ -n "${frontend_pid}" ]] && kill -0 "${frontend_pid}" 2>/dev/null; then
      kill -TERM "${frontend_pid}" 2>/dev/null || true
      wait "${frontend_pid}" 2>/dev/null || true
    fi
    "${BACKEND_SCRIPT}" down || true
  }

  trap cleanup INT TERM EXIT

  pnpm --dir "${ROOT_DIR}/frontend" dev &
  frontend_pid=$!
  wait "${frontend_pid}"
}

main() {
  local cmd="${1:-up}"
  if [[ $# -gt 0 ]]; then
    shift
  fi

  case "${cmd}" in
    up)
      run_fullstack "up" "$@"
      ;;
    down)
      "${BACKEND_SCRIPT}" down
      ;;
    restart)
      run_fullstack "restart" "$@"
      ;;
    clean)
      "${BACKEND_SCRIPT}" clean
      ;;
    status)
      "${BACKEND_SCRIPT}" status
      ;;
    -h|--help|help)
      usage
      ;;
    --build|-b)
      run_fullstack "up" "--build" "$@"
      ;;
    *)
      echo "[ERROR] 未知命令: ${cmd}" >&2
      usage >&2
      exit 1
      ;;
  esac
}

main "$@"
