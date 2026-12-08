#!/usr/bin/env bash
# hundunChat 进程管理（不使用 Docker，不需要管理员权限）
#
# 用法：./hundun-chat.sh {start|stop|restart|status|logs}
#   start    启动后端（Java）与网页服务（Node）。后端意外退出后 5 秒自动重启
#   stop     停止全部进程
#   restart  重启（代码或配置更新后使用）
#   status   查看运行状态
#   logs     持续输出日志（Ctrl+C 退出，不影响服务）
#
# 所有运行期文件都在 deploy/native/run/ 下，删除该目录即可彻底清理。
set -euo pipefail

BASE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd "$BASE_DIR/../.." && pwd)"
RUN_DIR="$BASE_DIR/run"
LOG_DIR="$RUN_DIR/logs"
ENV_FILE="$BASE_DIR/.env"

[[ -f "$ENV_FILE" ]] || { echo "缺少 $ENV_FILE：请复制 .env.example 为 .env 并填写" >&2; exit 1; }
# shellcheck disable=SC1090
set -a; source "$ENV_FILE"; set +a

WEB_PORT="${WEB_PORT:-8080}"
WEB_HOST="${WEB_HOST:-127.0.0.1}"
API_PORT="${API_PORT:-5758}"
JAVA_OPTS="${JAVA_OPTS:--Xmx512m}"
APP_JAR="$RUN_DIR/app.jar"

mkdir -p "$LOG_DIR"

need() { command -v "$1" >/dev/null 2>&1 || { echo "缺少命令：$1" >&2; exit 1; }; }

backend_pid()  { [[ -f "$RUN_DIR/backend.pid" ]] && cat "$RUN_DIR/backend.pid" || true; }
web_pid()      { [[ -f "$RUN_DIR/web.pid" ]] && cat "$RUN_DIR/web.pid" || true; }
alive()        { local p; p="$1"; [[ -n "$p" ]] && kill -0 "$p" 2>/dev/null; }

start_backend() {
  need java
  [[ -f "$APP_JAR" ]] || { echo "缺少 $APP_JAR：请先运行 setup.sh 构建" >&2; exit 1; }
  # 后端通过环境变量读取全部配置；端口用 SERVER_PORT 指定，避免与服务器上已有的服务冲突
  SERVER_PORT="$API_PORT" setsid bash -c '
    while true; do
      java '"$JAVA_OPTS"' -jar "'"$APP_JAR"'"
      echo "$(date "+%F %T") 后端退出（代码 $?），5 秒后重启" >> "'"$LOG_DIR/backend.log"'"
      sleep 5
    done' >>"$LOG_DIR/backend.log" 2>&1 &
  echo $! >"$RUN_DIR/backend.pid"
  # setsid 之后子进程有自己的进程组；pid 文件记录的是循环本身，停止时按进程组结束
  sleep 1
  echo "后端已启动（端口 $API_PORT），日志：$LOG_DIR/backend.log"
}

start_web() {
  need node
  [[ -f "$RUN_DIR/web/index.html" ]] || { echo "前端尚未构建：请先运行 setup.sh" >&2; exit 1; }
  # 与后端一样用 setsid 放进独立进程组，停止时按进程组结束，不会误伤其他进程
  WEB_PORT="$WEB_PORT" WEB_HOST="$WEB_HOST" API_UPSTREAM="http://127.0.0.1:$API_PORT" \
    STATIC_ROOT="$RUN_DIR/web" \
    setsid node "$BASE_DIR/server.mjs" >>"$LOG_DIR/web.log" 2>&1 &
  echo $! >"$RUN_DIR/web.pid"
  echo "网页服务已启动 http://$WEB_HOST:$WEB_PORT，日志：$LOG_DIR/web.log"
}

stop_one() {
  local name="$1" pid
  pid="$("$2")"
  if alive "$pid"; then
    # 负号表示结束整个进程组（后端的看护循环 + Java 进程）
    kill -TERM -- -"$pid" 2>/dev/null || kill -TERM "$pid" 2>/dev/null || true
    for _ in $(seq 1 20); do alive "$pid" || break; sleep 0.5; done
    alive "$pid" && kill -KILL -- -"$pid" 2>/dev/null || true
    echo "$name 已停止"
  else
    echo "$name 未在运行"
  fi
  rm -f "$RUN_DIR/$name.pid"
}

do_status() {
  local bp wp ok=0
  bp="$(backend_pid)"; wp="$(web_pid)"
  if alive "$bp"; then echo "后端：运行中 (pid $bp，端口 $API_PORT)"; else echo "后端：未运行"; ok=1; fi
  if alive "$wp"; then
    echo "网页：运行中 (pid $wp，http://$WEB_HOST:$WEB_PORT)"
  else
    echo "网页：未运行"; ok=1
  fi
  if command -v curl >/dev/null 2>&1; then
    local code
    code="$(curl -s -o /dev/null -m 5 -w '%{http_code}' "http://127.0.0.1:$API_PORT/user/register/captcha-config" || true)"
    echo "后端自检：HTTP ${code:-无响应}（200 为正常）"
    [[ "$code" == "200" ]] || ok=1
    code="$(curl -s -o /dev/null -m 5 -w '%{http_code}' "http://127.0.0.1:$WEB_PORT/" || true)"
    echo "网页自检：HTTP ${code:-无响应}（200 为正常）"
    [[ "$code" == "200" ]] || ok=1
  fi
  return "$ok"
}

case "${1:-}" in
  start)
    if alive "$(backend_pid)" || alive "$(web_pid)"; then echo "已在运行，如需重启请用 restart"; exit 1; fi
    start_backend
    start_web
    ;;
  stop)
    stop_one web web_pid
    stop_one backend backend_pid
    ;;
  restart)
    "$0" stop || true
    sleep 1
    "$0" start
    ;;
  status) do_status ;;
  logs) tail -n 50 -f "$LOG_DIR/backend.log" "$LOG_DIR/web.log" ;;
  *)
    sed -n '2,12p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
    exit 1
    ;;
esac
