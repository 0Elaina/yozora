#!/usr/bin/env bash
# Yozora 后端 6 个微服务本地一键启停脚本
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
LOG_DIR="${BACKEND_DIR}/logs"
PID_DIR="${LOG_DIR}/.pids"

JAVA_OPTS_STR="${YOZORA_JAVA_OPTS:--Xms128m -Xmx512m}"
HEALTH_TIMEOUT_SECONDS="${YOZORA_HEALTH_TIMEOUT:-90}"

ALL_SERVICES=(
  "yozora-user"
  "yozora-file"
  "yozora-anime"
  "yozora-interaction"
  "yozora-search"
  "yozora-gateway"
)

declare -A SERVICE_PORTS=(
  ["yozora-user"]=8081
  ["yozora-anime"]=8082
  ["yozora-file"]=8083
  ["yozora-interaction"]=8084
  ["yozora-search"]=8085
  ["yozora-gateway"]=8080
)

declare -A SERVICE_MODULES=(
  ["yozora-user"]="yozora-user/yozora-user-server"
  ["yozora-file"]="yozora-file/yozora-file-server"
  ["yozora-anime"]="yozora-anime/yozora-anime-server"
  ["yozora-interaction"]="yozora-interaction/yozora-interaction-server"
  ["yozora-search"]="yozora-search/yozora-search-server"
  ["yozora-gateway"]="yozora-gateway"
)

usage() {
  cat <<'EOF'
用法: ./backend/scripts/dev.sh <命令> [选项] [服务名...]

命令:
  up [--build] [服务...]       启动后端服务（默认全部 6 个；缺 JAR 自动打包，传 --build 清理重编）
  down [服务...]               优雅停止托管的后端服务
  restart [--build] [服务...]  重启后端服务
  clean                        清理全部后端构建产物（./mvnw -T 1C clean，需先停服）
  status                       查看 6 个后端服务运行与健康状态
  logs <服务名>                持续查看指定服务控制台日志

可用服务名:
  yozora-user (8081)  yozora-anime (8082)  yozora-file (8083)
  yozora-interaction (8084)  yozora-search (8085)  yozora-gateway (8080)
EOF
}

validate_service() {
  if [[ -z "${SERVICE_PORTS[$1]+x}" ]]; then
    echo "[ERROR] 未知服务名: $1（可用: ${ALL_SERVICES[*]}）" >&2
    exit 1
  fi
}

find_service_jar() {
  local module_dir="${BACKEND_DIR}/${SERVICE_MODULES[$1]}"
  local artifact
  artifact="$(basename "${module_dir}")"
  local candidate
  shopt -s nullglob
  for candidate in "${module_dir}/target/${artifact}"-*.jar; do
    case "${candidate}" in
      *-sources.jar|*-javadoc.jar|*-plain.jar) continue ;;
      *) shopt -u nullglob; printf '%s' "${candidate}"; return 0 ;;
    esac
  done
  shopt -u nullglob
}

pid_file_of() { printf '%s/%s.pid' "${PID_DIR}" "$1"; }
console_log_of() { printf '%s/%s.console.log' "${LOG_DIR}" "$1"; }

# 只读校验托管进程是否仍为本仓库对应服务的 JVM（防 PID 复用误杀）
read_live_pid() {
  local svc="$1"
  local pf
  pf="$(pid_file_of "${svc}")"
  [[ -f "${pf}" ]] || return 1

  local pid=""
  IFS='|' read -r pid _ < "${pf}" || true
  [[ "${pid}" =~ ^[0-9]+$ ]] || return 1
  kill -0 "${pid}" 2>/dev/null || return 1

  local expected="${BACKEND_DIR}/${SERVICE_MODULES[${svc}]}/target/"
  if [[ -r "/proc/${pid}/cmdline" ]] && tr '\0' '\n' < "/proc/${pid}/cmdline" 2>/dev/null | grep -Fq -- "${expected}"; then
    printf '%s' "${pid}"
    return 0
  fi
  return 1
}

is_port_listening() {
  local port="$1"
  if command -v ss >/dev/null 2>&1; then
    ss -ltn "sport = :${port}" 2>/dev/null | tail -n +2 | grep -q .
    return $?
  fi
  (echo >/dev/tcp/127.0.0.1/"${port}") >/dev/null 2>&1
}

check_health() {
  local body
  body="$(curl -fsS --max-time 2 "http://127.0.0.1:$1/actuator/health" 2>/dev/null || true)"
  printf '%s' "${body}" | grep -qE '"status"[[:space:]]*:[[:space:]]*"UP"'
}

needs_build() {
  local force_build="$1"
  shift
  [[ "${force_build}" == "true" ]] && return 0
  local svc
  for svc in "$@"; do
    [[ -z "$(find_service_jar "${svc}")" ]] && return 0
  done
  return 1
}

assert_no_running() {
  local action="$1"
  shift
  local running=() svc skip ex
  for svc in "${ALL_SERVICES[@]}"; do
    skip="false"
    for ex in "$@"; do
      [[ "${svc}" == "${ex}" ]] && skip="true" && break
    done
    [[ "${skip}" == "true" ]] && continue
    if read_live_pid "${svc}" >/dev/null; then
      running+=("${svc}")
    fi
  done
  if [[ ${#running[@]} -gt 0 ]]; then
    echo "[ERROR] ${action}前请先停止运行中的托管服务: ${running[*]}" >&2
    echo "请先执行 ./backend/scripts/dev.sh down，或执行全量 ./backend/scripts/dev.sh restart --build" >&2
    exit 1
  fi
}

build_backend() {
  assert_no_running "重新打包"
  echo "[INFO] 正在并行清理并打包后端 JAR（./mvnw -T 1C -DskipTests clean package）..."
  (cd "${BACKEND_DIR}" && ./mvnw -T 1C -DskipTests clean package)
}

clean_backend() {
  assert_no_running "清理构建产物"
  echo "[INFO] 正在清理后端构建产物（./mvnw -T 1C clean）..."
  (cd "${BACKEND_DIR}" && ./mvnw -T 1C clean)
}

stop_services() {
  local targets=("$@")
  if [[ ${#targets[@]} -eq 0 ]]; then
    targets=("yozora-gateway" "yozora-search" "yozora-interaction" "yozora-anime" "yozora-file" "yozora-user")
  fi

  local svc pid port stopping=() external=()
  for svc in "${targets[@]}"; do
    validate_service "${svc}"
  done

  for svc in "${targets[@]}"; do
    port="${SERVICE_PORTS[${svc}]}"
    if pid="$(read_live_pid "${svc}")"; then
      kill -TERM "${pid}" 2>/dev/null || true
      stopping+=("${svc}")
      echo "[STOP] 正在优雅停止 ${svc} (PID=${pid})..."
    else
      rm -f "$(pid_file_of "${svc}")"
      if is_port_listening "${port}"; then
        external+=("${svc}(${port})")
      fi
    fi
  done

  if [[ ${#stopping[@]} -eq 0 ]]; then
    echo "[INFO] 当前没有由本脚本托管的运行中后端服务"
    [[ ${#external[@]} -gt 0 ]] && echo "[WARN] 以下端口仍被外部进程占用: ${external[*]}" >&2
    return 0
  fi

  local deadline=$((SECONDS + 30)) still=()
  while [[ ${#stopping[@]} -gt 0 ]]; do
    still=()
    for svc in "${stopping[@]}"; do
      if read_live_pid "${svc}" >/dev/null; then
        still+=("${svc}")
      else
        rm -f "$(pid_file_of "${svc}")"
        echo "[DOWN] ${svc} 已停止"
      fi
    done
    stopping=("${still[@]}")
    [[ ${#stopping[@]} -eq 0 ]] && break
    if ((SECONDS >= deadline)); then
      for svc in "${stopping[@]}"; do
        if pid="$(read_live_pid "${svc}")"; then
          echo "[WARN] ${svc} (PID=${pid}) 优雅停机超时，强制终止"
          kill -KILL "${pid}" 2>/dev/null || true
        fi
        rm -f "$(pid_file_of "${svc}")"
      done
      break
    fi
    sleep 1
  done

  [[ ${#external[@]} -gt 0 ]] && echo "[WARN] 以下端口仍被外部进程占用: ${external[*]}" >&2
  return 0
}

start_services() {
  local force_build="$1"
  shift
  local targets=("$@")
  [[ ${#targets[@]} -eq 0 ]] && targets=("${ALL_SERVICES[@]}")

  local svc
  for svc in "${targets[@]}"; do
    validate_service "${svc}"
  done

  mkdir -p "${LOG_DIR}" "${PID_DIR}"
  if needs_build "${force_build}" "${targets[@]}"; then
    build_backend
  fi

  local started=() java_opts=()
  read -r -a java_opts <<< "${JAVA_OPTS_STR}"

  rollback_on_fail() {
    if [[ ${#started[@]} -gt 0 ]]; then
      echo "" >&2
      echo "[WARN] 启动失败或被中断，正在回收本次拉起的 ${#started[@]} 个服务..." >&2
      stop_services "${started[@]}" || true
    fi
  }
  trap 'rollback_on_fail' EXIT
  trap 'exit 130' INT TERM

  cd "${BACKEND_DIR}"
  local port pid jar clog
  for svc in "${targets[@]}"; do
    port="${SERVICE_PORTS[${svc}]}"
    if pid="$(read_live_pid "${svc}")"; then
      echo "[SKIP] ${svc} 已在运行中 (PID=${pid}, port=${port})"
      continue
    fi
    rm -f "$(pid_file_of "${svc}")"
    if is_port_listening "${port}"; then
      echo "[WARN] 端口 ${port} 已被外部进程占用，跳过启动 ${svc}"
      continue
    fi

    jar="$(find_service_jar "${svc}")"
    if [[ -z "${jar}" ]]; then
      echo "[ERROR] 未找到 ${svc} 的可执行 JAR" >&2
      exit 1
    fi

    clog="$(console_log_of "${svc}")"
    nohup java "${java_opts[@]}" -jar "${jar}" > "${clog}" 2>&1 < /dev/null &
    pid=$!
    printf '%s\n' "${pid}" > "$(pid_file_of "${svc}")"
    started+=("${svc}")
    echo "[START] ${svc} (PID=${pid}, port=${port})"
  done

  echo "[INFO] 等待 ${#targets[@]} 个服务就绪（超时 ${HEALTH_TIMEOUT_SECONDS}s）..."
  local deadline=$((SECONDS + HEALTH_TIMEOUT_SECONDS))
  local pending=("${targets[@]}") next_pending=()
  while [[ ${#pending[@]} -gt 0 ]]; do
    next_pending=()
    for svc in "${pending[@]}"; do
      port="${SERVICE_PORTS[${svc}]}"
      if [[ -f "$(pid_file_of "${svc}")" ]] && ! read_live_pid "${svc}" >/dev/null; then
        echo "[ERROR] ${svc} 启动失败或已异常退出，最近日志如下：" >&2
        tail -n 30 "$(console_log_of "${svc}")" >&2 || true
        exit 1
      fi
      if check_health "${port}"; then
        echo "[READY] ${svc} (http://127.0.0.1:${port})"
      else
        next_pending+=("${svc}")
      fi
    done
    pending=("${next_pending[@]}")
    [[ ${#pending[@]} -eq 0 ]] && break
    if ((SECONDS >= deadline)); then
      echo "[ERROR] 以下服务在 ${HEALTH_TIMEOUT_SECONDS}s 内未就绪: ${pending[*]}" >&2
      echo "可使用 ./backend/scripts/dev.sh logs <服务名> 排查详情" >&2
      exit 1
    fi
    sleep 1
  done

  started=()
  trap - EXIT INT TERM
  echo ""
  print_status
  echo "聚合文档: http://localhost:8080/swagger-ui.html"
}

print_status() {
  printf '%-20s %-6s %-8s %-10s %-8s\n' "SERVICE" "PORT" "PID" "PROCESS" "HEALTH"
  printf '%-20s %-6s %-8s %-10s %-8s\n' "--------------------" "------" "--------" "----------" "--------"
  local svc port pid proc health
  for svc in "${ALL_SERVICES[@]}"; do
    port="${SERVICE_PORTS[${svc}]}"
    pid="-"
    proc="STOPPED"
    health="DOWN"
    if pid="$(read_live_pid "${svc}")"; then
      proc="RUNNING"
    elif is_port_listening "${port}"; then
      pid="-"
      proc="EXTERNAL"
    else
      pid="-"
    fi
    check_health "${port}" && health="UP"
    printf '%-20s %-6s %-8s %-10s %-8s\n' "${svc}" "${port}" "${pid}" "${proc}" "${health}"
  done
}

tail_logs() {
  local svc="${1:-}"
  if [[ -z "${svc}" ]]; then
    echo "[ERROR] 请指定服务名，例如: ./backend/scripts/dev.sh logs yozora-user" >&2
    exit 1
  fi
  validate_service "${svc}"
  local clog
  clog="$(console_log_of "${svc}")"
  if [[ ! -f "${clog}" ]]; then
    echo "[ERROR] 未找到日志文件: ${clog}" >&2
    exit 1
  fi
  exec tail -n 100 -f "${clog}"
}

parse_build_and_services() {
  PARSED_BUILD="false"
  PARSED_SERVICES=()
  while [[ $# -gt 0 ]]; do
    case "$1" in
      --build|-b) PARSED_BUILD="true" ;;
      -h|--help) usage; exit 0 ;;
      *) PARSED_SERVICES+=("$1") ;;
    esac
    shift
  done
}

main() {
  local cmd="${1:-status}"
  shift || true

  case "${cmd}" in
    up)
      parse_build_and_services "$@"
      start_services "${PARSED_BUILD}" "${PARSED_SERVICES[@]}"
      ;;
    down)
      stop_services "$@"
      ;;
    restart)
      parse_build_and_services "$@"
      local targets=("${PARSED_SERVICES[@]}")
      [[ ${#targets[@]} -eq 0 ]] && targets=("${ALL_SERVICES[@]}")
      local svc
      for svc in "${targets[@]}"; do
        validate_service "${svc}"
      done
      if needs_build "${PARSED_BUILD}" "${targets[@]}"; then
        assert_no_running "重新打包" "${targets[@]}"
      fi
      stop_services "${targets[@]}"
      start_services "${PARSED_BUILD}" "${targets[@]}"
      ;;
    clean)
      clean_backend
      ;;
    status)
      print_status
      ;;
    logs)
      tail_logs "${1:-}"
      ;;
    -h|--help|help)
      usage
      ;;
    *)
      echo "[ERROR] 未知命令: ${cmd}" >&2
      usage >&2
      exit 1
      ;;
  esac
}

main "$@"
