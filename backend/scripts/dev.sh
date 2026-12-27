#!/usr/bin/env bash
# Yozora 后端 6 个微服务本地一键启停管理脚本（Fat JAR + 进程身份校验 + 启动回滚 + Actuator 健康探活 + 优雅停机）
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
LOG_DIR="${BACKEND_DIR}/logs"
PID_DIR="${LOG_DIR}/.pids"

JAVA_OPTS_STR="${YOZORA_JAVA_OPTS:--Xms128m -Xmx512m}"
HEALTH_TIMEOUT_SECONDS="${YOZORA_HEALTH_TIMEOUT:-90}"

# 服务顺序：5 个业务服务 + 网关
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
  up [--build] [服务...]       启动后端服务（默认全部 6 个；已有 JAR 直接秒启，缺 JAR 自动打包，传 --build 清理后重编）
  down [服务...]               优雅停止后端服务（发送 SIGTERM 等待 Spring 优雅停机）
  restart [--build] [服务...]  重启后端服务
  clean                        清理全部后端模块构建产物（./mvnw -T 1C clean，需先停服）
  status                       查看 6 个后端服务运行与健康状态
  logs <服务名>                持续查看指定服务控制台日志（Ctrl+C 退出查看不影响服务）

可用服务名:
  yozora-user (8081)  yozora-anime (8082)  yozora-file (8083)
  yozora-interaction (8084)  yozora-search (8085)  yozora-gateway (8080)
EOF
}

validate_service() {
  local svc="$1"
  if [[ -z "${SERVICE_PORTS[${svc}]+x}" ]]; then
    echo "[ERROR] 未知服务名: ${svc}" >&2
    echo "可用服务: ${ALL_SERVICES[*]}" >&2
    exit 1
  fi
}

find_service_jar() {
  local svc="$1"
  local module_dir="${BACKEND_DIR}/${SERVICE_MODULES[${svc}]}"
  local artifact
  artifact="$(basename "${module_dir}")"
  local jar=""
  shopt -s nullglob
  for candidate in "${module_dir}/target/${artifact}"-*.jar; do
    case "${candidate}" in
      *-sources.jar|*-javadoc.jar|*-plain.jar) continue ;;
      *) jar="${candidate}"; break ;;
    esac
  done
  shopt -u nullglob
  printf '%s' "${jar}"
}

pid_file_of() {
  printf '%s/%s.pid' "${PID_DIR}" "$1"
}

console_log_of() {
  printf '%s/%s.console.log' "${LOG_DIR}" "$1"
}

# 读取 Linux /proc/<pid>/stat 第 22 列启动时钟，防 PID 复用误杀
read_proc_start_ticks() {
  local pid="$1"
  local stat_file="/proc/${pid}/stat"
  [[ -r "${stat_file}" ]] || return 1
  local content
  content="$(cat "${stat_file}" 2>/dev/null || true)"
  [[ -n "${content}" ]] || return 1
  local rest="${content##*) }"
  local fields=()
  read -r -a fields <<< "${rest}"
  [[ -n "${fields[19]:-}" ]] || return 1
  printf '%s' "${fields[19]}"
}

# 校验进程 argv 中是否包含目标可执行 JAR 绝对路径
proc_matches_jar() {
  local pid="$1"
  local expected_jar="$2"
  local cmdline_file="/proc/${pid}/cmdline"
  [[ -r "${cmdline_file}" ]] || return 1
  tr '\0' '\n' < "${cmdline_file}" 2>/dev/null | grep -Fqx -- "${expected_jar}"
}

proc_matches_identity() {
  local pid="$1"
  local expected_ticks="$2"
  local expected_jar="$3"
  [[ -n "${pid}" && -n "${expected_ticks}" && -n "${expected_jar}" ]] || return 1
  kill -0 "${pid}" 2>/dev/null || return 1
  local current_ticks=""
  current_ticks="$(read_proc_start_ticks "${pid}" || true)"
  [[ "${current_ticks}" == "${expected_ticks}" ]] && proc_matches_jar "${pid}" "${expected_jar}"
}

write_pid_record() {
  local svc="$1"
  local pid="$2"
  local start_ticks="$3"
  local jar="$4"
  printf '%s|%s|%s\n' "${pid}" "${start_ticks}" "${jar}" > "$(pid_file_of "${svc}")"
}

read_live_pid() {
  local svc="$1"
  local prune_stale="${2:-false}"
  local pf
  pf="$(pid_file_of "${svc}")"
  if [[ ! -f "${pf}" ]]; then
    return 1
  fi

  local pid="" expected_ticks="" expected_jar=""
  IFS='|' read -r pid expected_ticks expected_jar < "${pf}" || true

  if ! proc_matches_identity "${pid}" "${expected_ticks}" "${expected_jar}"; then
    if [[ "${prune_stale}" == "true" ]]; then
      rm -f "${pf}"
    fi
    return 1
  fi

  printf '%s' "${pid}"
  return 0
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
  local port="$1"
  local body
  body="$(curl -fsS --max-time 2 "http://127.0.0.1:${port}/actuator/health" 2>/dev/null || true)"
  printf '%s' "${body}" | grep -qE '"status"[[:space:]]*:[[:space:]]*"UP"'
}

is_in_list() {
  local needle="$1"
  shift
  local item
  for item in "$@"; do
    if [[ "${item}" == "${needle}" ]]; then
      return 0
    fi
  done
  return 1
}

path_hits_backend_target() {
  local cwd="$1"
  local raw="$2"
  [[ -n "${raw}" ]] || return 1
  local resolved="${raw}"
  if [[ "${raw}" != /* ]]; then
    [[ -n "${cwd}" ]] || return 1
    resolved="${cwd}/${raw}"
  fi
  resolved="$(realpath -m -- "${resolved}" 2>/dev/null || printf '%s' "${resolved}")"
  [[ "${resolved}" == "${BACKEND_DIR}/"* && ("${resolved}" == *"/target" || "${resolved}" == *"/target/"*) ]]
}

java_proc_uses_backend_target() {
  local pid="$1"
  local cmdline_file="/proc/${pid}/cmdline"
  [[ -r "${cmdline_file}" ]] || return 1

  local args=()
  local arg=""
  while IFS= read -r -d '' arg || [[ -n "${arg}" ]]; do
    args+=("${arg}")
  done < "${cmdline_file}"
  [[ ${#args[@]} -gt 0 ]] || return 1

  local cwd=""
  cwd="$(readlink -f "/proc/${pid}/cwd" 2>/dev/null || true)"

  local i=0
  local n=${#args[@]}
  while ((i < n)); do
    arg="${args[${i}]}"
    if [[ "${arg}" == *"${BACKEND_DIR}/"* && ("${arg}" == *"/target/"* || "${arg}" == *"/target" || "${arg}" == *"com.nep.yozora."*) ]]; then
      return 0
    fi
    case "${arg}" in
      -jar)
        if ((i + 1 < n)) && path_hits_backend_target "${cwd}" "${args[$((i + 1))]}"; then
          return 0
        fi
        i=$((i + 2))
        continue
        ;;
      -cp|-classpath|--class-path)
        if ((i + 1 < n)); then
          local cp_entries=()
          IFS=':' read -r -a cp_entries <<< "${args[$((i + 1))]}"
          local entry
          for entry in "${cp_entries[@]}"; do
            if path_hits_backend_target "${cwd}" "${entry}"; then
              return 0
            fi
          done
        fi
        i=$((i + 2))
        continue
        ;;
      --class-path=*)
        local cp_entries=()
        IFS=':' read -r -a cp_entries <<< "${arg#--class-path=}"
        local entry
        for entry in "${cp_entries[@]}"; do
          if path_hits_backend_target "${cwd}" "${entry}"; then
            return 0
          fi
        done
        ;;
    esac
    i=$((i + 1))
  done
  return 1
}

find_workspace_java_pids() {
  local pid
  while IFS= read -r pid; do
    [[ -n "${pid}" ]] || continue
    if java_proc_uses_backend_target "${pid}"; then
      printf '%s\n' "${pid}"
    fi
  done < <(ps -eo pid=,comm= | awk '$2 == "java" { print $1 }')
}

should_build_targets() {
  local force_build="$1"
  shift
  if [[ "${force_build}" == "true" ]]; then
    return 0
  fi
  local svc
  for svc in "$@"; do
    if [[ -z "$(find_service_jar "${svc}")" ]]; then
      return 0
    fi
  done
  return 1
}

assert_no_running_services() {
  local action_desc="$1"
  shift
  local excluded_services=("$@")
  local excluded_pids=()
  local known_managed_pids=()
  local running=()
  local svc pid

  for svc in "${ALL_SERVICES[@]}"; do
    if pid="$(read_live_pid "${svc}")"; then
      known_managed_pids+=("${pid}")
      if [[ ${#excluded_services[@]} -gt 0 ]] && is_in_list "${svc}" "${excluded_services[@]}"; then
        excluded_pids+=("${pid}")
      else
        running+=("${svc}")
      fi
    fi
  done

  local external_pids=()
  local ws_pid
  while IFS= read -r ws_pid; do
    [[ -n "${ws_pid}" ]] || continue
    if [[ ${#known_managed_pids[@]} -gt 0 ]] && is_in_list "${ws_pid}" "${known_managed_pids[@]}"; then
      continue
    fi
    if [[ ${#excluded_pids[@]} -gt 0 ]] && is_in_list "${ws_pid}" "${excluded_pids[@]}"; then
      continue
    fi
    external_pids+=("${ws_pid}")
  done < <(find_workspace_java_pids)

  local blocked="false"
  if [[ ${#running[@]} -gt 0 ]]; then
    echo "[ERROR] ${action_desc}前请先停止运行中的托管后端服务: ${running[*]}" >&2
    echo "请先执行 ./backend/scripts/dev.sh down，或直接执行 ./backend/scripts/dev.sh restart --build（全量重启）" >&2
    blocked="true"
  fi
  if [[ ${#external_pids[@]} -gt 0 ]]; then
    echo "[ERROR] 检测到非本脚本托管的本仓库 Java 进程正在使用构建目录 (PID: ${external_pids[*]})，请先手动停止（如 IDE 中运行的服务）" >&2
    blocked="true"
  fi
  if [[ "${blocked}" == "true" ]]; then
    exit 1
  fi
}

build_backend() {
  assert_no_running_services "清理并重新打包后端 JAR"
  echo "[INFO] 正在并行清理并打包后端可执行 JAR（./mvnw -T 1C -DskipTests clean package）..."
  (cd "${BACKEND_DIR}" && ./mvnw -T 1C -DskipTests clean package)
}

clean_backend() {
  assert_no_running_services "清理后端构建产物"
  echo "[INFO] 正在清理后端构建产物（./mvnw -T 1C clean）..."
  (cd "${BACKEND_DIR}" && ./mvnw -T 1C clean)
}

start_services() {
  local force_build="$1"
  shift
  local targets=("$@")
  if [[ ${#targets[@]} -eq 0 ]]; then
    targets=("${ALL_SERVICES[@]}")
  fi

  local svc
  for svc in "${targets[@]}"; do
    validate_service "${svc}"
  done

  mkdir -p "${LOG_DIR}" "${PID_DIR}"

  local need_build="false"
  if should_build_targets "${force_build}" "${targets[@]}"; then
    if [[ "${force_build}" != "true" ]]; then
      echo "[INFO] 检测到目标服务缺少可执行 JAR，自动触发打包..."
    fi
    need_build="true"
  fi

  if [[ "${need_build}" == "true" ]]; then
    build_backend
  fi

  local started_records=()
  local managed_targets=()
  local java_opts=()
  read -r -a java_opts <<< "${JAVA_OPTS_STR}"

  rollback_started() {
    if [[ ${#started_records[@]} -eq 0 ]]; then
      return 0
    fi
    local to_rollback=("${started_records[@]}")
    started_records=()
    echo "" >&2
    echo "[WARN] 启动失败或被中断，正在回收本次拉起的 ${#to_rollback[@]} 个服务..." >&2

    local entry
    for entry in "${to_rollback[@]}"; do
      local r_svc="" r_pid="" r_ticks="" r_jar=""
      IFS='|' read -r r_svc r_pid r_ticks r_jar <<< "${entry}"
      if proc_matches_identity "${r_pid}" "${r_ticks}" "${r_jar}"; then
        kill -TERM "${r_pid}" 2>/dev/null || true
      fi
    done

    local rb_deadline=$((SECONDS + 15))
    local remaining=("${to_rollback[@]}")
    while [[ ${#remaining[@]} -gt 0 ]]; do
      local next_remaining=()
      for entry in "${remaining[@]}"; do
        local r_svc="" r_pid="" r_ticks="" r_jar=""
        IFS='|' read -r r_svc r_pid r_ticks r_jar <<< "${entry}"
        if proc_matches_identity "${r_pid}" "${r_ticks}" "${r_jar}"; then
          next_remaining+=("${entry}")
        else
          rm -f "$(pid_file_of "${r_svc}")"
        fi
      done
      remaining=("${next_remaining[@]}")
      if [[ ${#remaining[@]} -eq 0 ]]; then
        break
      fi
      if ((SECONDS >= rb_deadline)); then
        for entry in "${remaining[@]}"; do
          local r_svc="" r_pid="" r_ticks="" r_jar=""
          IFS='|' read -r r_svc r_pid r_ticks r_jar <<< "${entry}"
          if proc_matches_identity "${r_pid}" "${r_ticks}" "${r_jar}"; then
            kill -KILL "${r_pid}" 2>/dev/null || true
          fi
          rm -f "$(pid_file_of "${r_svc}")"
        done
        break
      fi
      sleep 1
    done
  }

  trap 'rollback_started' EXIT
  trap 'exit 130' INT TERM

  cd "${BACKEND_DIR}"
  for svc in "${targets[@]}"; do
    local port="${SERVICE_PORTS[${svc}]}"
    local pid=""
    if pid="$(read_live_pid "${svc}" true)"; then
      echo "[SKIP] ${svc} 已在运行中 (PID=${pid}, port=${port})"
      managed_targets+=("${svc}")
      continue
    fi
    if is_port_listening "${port}"; then
      echo "[WARN] 端口 ${port} 已被外部进程占用，跳过启动 ${svc}（可能已在 IDE 中运行）"
      continue
    fi

    local jar
    jar="$(find_service_jar "${svc}")"
    if [[ -z "${jar}" ]]; then
      echo "[ERROR] 未找到 ${svc} 的可执行 JAR" >&2
      exit 1
    fi

    local clog
    clog="$(console_log_of "${svc}")"
    nohup java "${java_opts[@]}" -jar "${jar}" > "${clog}" 2>&1 < /dev/null &
    local launched_pid=$!
    local start_ticks=""
    start_ticks="$(read_proc_start_ticks "${launched_pid}" || true)"
    started_records+=("${svc}|${launched_pid}|${start_ticks}|${jar}")
    write_pid_record "${svc}" "${launched_pid}" "${start_ticks}" "${jar}"
    managed_targets+=("${svc}")
    echo "[START] ${svc} (PID=${launched_pid}, port=${port})"
  done

  echo "[INFO] 等待 ${#targets[@]} 个服务就绪（超时 ${HEALTH_TIMEOUT_SECONDS}s）..."
  local deadline=$((SECONDS + HEALTH_TIMEOUT_SECONDS))
  local pending=("${targets[@]}")

  while [[ ${#pending[@]} -gt 0 ]]; do
    local next_pending=()
    for svc in "${pending[@]}"; do
      local port="${SERVICE_PORTS[${svc}]}"
      local is_managed="false"
      local m
      for m in "${managed_targets[@]}"; do
        if [[ "${m}" == "${svc}" ]]; then
          is_managed="true"
          break
        fi
      done

      if [[ "${is_managed}" == "true" ]] && ! read_live_pid "${svc}" >/dev/null; then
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
    if [[ ${#pending[@]} -eq 0 ]]; then
      break
    fi
    if ((SECONDS >= deadline)); then
      echo "[ERROR] 以下服务在 ${HEALTH_TIMEOUT_SECONDS}s 内未就绪: ${pending[*]}" >&2
      echo "可使用 ./backend/scripts/dev.sh logs <服务名> 排查详情" >&2
      exit 1
    fi
    sleep 1
  done

  started_records=()
  trap - EXIT INT TERM
  echo ""
  print_status
  echo "聚合文档: http://localhost:8080/swagger-ui.html"
}

stop_services() {
  local targets=("$@")
  if [[ ${#targets[@]} -eq 0 ]]; then
    # 停服时优先停网关，再停业务服务
    targets=(
      "yozora-gateway"
      "yozora-search"
      "yozora-interaction"
      "yozora-anime"
      "yozora-file"
      "yozora-user"
    )
  fi

  local svc
  for svc in "${targets[@]}"; do
    validate_service "${svc}"
  done

  local stopping=()
  local external_running=()
  for svc in "${targets[@]}"; do
    local port="${SERVICE_PORTS[${svc}]}"
    local pid=""
    if pid="$(read_live_pid "${svc}" true)"; then
      kill -TERM "${pid}" 2>/dev/null || true
      stopping+=("${svc}")
      echo "[STOP] 正在优雅停止 ${svc} (PID=${pid})..."
    elif is_port_listening "${port}"; then
      external_running+=("${svc}(${port})")
    fi
  done

  if [[ ${#stopping[@]} -eq 0 ]]; then
    echo "[INFO] 当前没有由本脚本托管的运行中后端服务"
    if [[ ${#external_running[@]} -gt 0 ]]; then
      echo "[WARN] 以下服务端口仍被外部或非托管进程占用: ${external_running[*]}" >&2
    fi
    return 0
  fi

  local deadline=$((SECONDS + 30))
  while [[ ${#stopping[@]} -gt 0 ]]; do
    local still=()
    for svc in "${stopping[@]}"; do
      if read_live_pid "${svc}" true >/dev/null; then
        still+=("${svc}")
      else
        echo "[DOWN] ${svc} 已停止"
      fi
    done
    stopping=("${still[@]}")
    if [[ ${#stopping[@]} -eq 0 ]]; then
      break
    fi
    if ((SECONDS >= deadline)); then
      for svc in "${stopping[@]}"; do
        local pid=""
        if pid="$(read_live_pid "${svc}")"; then
          echo "[WARN] ${svc} (PID=${pid}) 优雅停机超时，强制终止"
          kill -KILL "${pid}" 2>/dev/null || true
          rm -f "$(pid_file_of "${svc}")"
        fi
      done
      break
    fi
    sleep 1
  done

  if [[ ${#external_running[@]} -gt 0 ]]; then
    echo "[WARN] 以下服务端口仍被外部或非托管进程占用: ${external_running[*]}" >&2
  fi
}

print_status() {
  printf '%-20s %-6s %-8s %-10s %-8s\n' "SERVICE" "PORT" "PID" "PROCESS" "HEALTH"
  printf '%-20s %-6s %-8s %-10s %-8s\n' "--------------------" "------" "--------" "----------" "--------"
  local svc
  for svc in "${ALL_SERVICES[@]}"; do
    local port="${SERVICE_PORTS[${svc}]}"
    local pid="-"
    local proc="STOPPED"
    local health="DOWN"
    if pid="$(read_live_pid "${svc}")"; then
      proc="RUNNING"
    elif is_port_listening "${port}"; then
      pid="-"
      proc="EXTERNAL"
    else
      pid="-"
    fi
    if check_health "${port}"; then
      health="UP"
    fi
    printf '%-20s %-6s %-8s %-10s %-8s\n' "${svc}" "${port}" "${pid}" "${proc}" "${health}"
  done
}

tail_logs() {
  local svc="${1:-}"
  if [[ -z "${svc}" ]]; then
    echo "[ERROR] 请指定要查看日志的服务名，例如: ./backend/scripts/dev.sh logs yozora-user" >&2
    exit 1
  fi
  validate_service "${svc}"
  local clog
  clog="$(console_log_of "${svc}")"
  if [[ ! -f "${clog}" ]]; then
    echo "[ERROR] 未找到日志文件: ${clog}（请先启动该服务）" >&2
    exit 1
  fi
  exec tail -n 100 -f "${clog}"
}

main() {
  local cmd="${1:-status}"
  shift || true

  case "${cmd}" in
    up)
      local force_build="false"
      local services=()
      while [[ $# -gt 0 ]]; do
        case "$1" in
          --build|-b) force_build="true" ;;
          -h|--help) usage; exit 0 ;;
          *) services+=("$1") ;;
        esac
        shift
      done
      start_services "${force_build}" "${services[@]}"
      ;;
    down)
      stop_services "$@"
      ;;
    restart)
      local force_build="false"
      local services=()
      while [[ $# -gt 0 ]]; do
        case "$1" in
          --build|-b) force_build="true" ;;
          -h|--help) usage; exit 0 ;;
          *) services+=("$1") ;;
        esac
        shift
      done
      local restart_targets=()
      if [[ ${#services[@]} -gt 0 ]]; then
        restart_targets=("${services[@]}")
      else
        restart_targets=("${ALL_SERVICES[@]}")
      fi
      local svc
      for svc in "${restart_targets[@]}"; do
        validate_service "${svc}"
      done
      if should_build_targets "${force_build}" "${restart_targets[@]}"; then
        assert_no_running_services "清理并重新打包后端 JAR" "${restart_targets[@]}"
      fi
      stop_services "${restart_targets[@]}"
      start_services "${force_build}" "${restart_targets[@]}"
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
