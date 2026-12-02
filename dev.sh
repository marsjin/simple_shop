#!/usr/bin/env bash
# ============================================================
# 极简商城 · 本地开发一键管理脚本
# 用法：
#   ./dev.sh start              启动全部服务（后端/前台/后台/智能客服）
#   ./dev.sh stop               停止全部服务
#   ./dev.sh restart            重启全部服务
#   ./dev.sh status             查看各服务运行状态
#   ./dev.sh logs [服务名]      跟踪日志：backend | shop | admin | chat
#
# 前置：JDK 21、Maven、Node 18+、Python3、本地 MySQL（simple_shop 库已初始化）
#
# 关键说明：
#   - 后端以 java -jar 启动，显式注入 UPLOAD_DIR（绝对路径）与 DB_PASSWORD。
#     不要用相对 ./uploads：工作目录一旦不在 backend/，图片就会 NoResourceFoundException。
#   - DB_USERNAME / DB_PASSWORD 从项目根目录 .env 读取。
#   - 每个服务用 PID 文件 + 端口双保险管理，start 会跳过已运行的服务。
#
# 日志：/tmp/simpleshop-{backend,shop,admin,chat}.log
# PID ：/tmp/simpleshop-{backend,shop,admin,chat}.pid
# ============================================================
set -uo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

LOCAL_BACKEND_PORT=8080
LOCAL_SHOP_PORT=5173
LOCAL_ADMIN_PORT=5174
LOCAL_CHAT_PORT=8000
CHAT_VENV="${CHAT_VENV:-/tmp/simpleshop-chat-venv}"

LOG_DIR=/tmp
PID_DIR=/tmp
BACKEND_JAR="$ROOT/backend/target/simple-shop-backend-1.0.0.jar"
UPLOAD_DIR_ABS="${UPLOAD_DIR:-$ROOT/backend/uploads}"

log_file() { echo "$LOG_DIR/simpleshop-$1.log"; }
pid_file() { echo "$PID_DIR/simpleshop-$1.pid"; }

port_pid() { lsof -nP -iTCP:"$1" -sTCP:LISTEN -t 2>/dev/null | head -n1; }
running() { [ -n "$(port_pid "$1")" ]; }

# 从项目根目录 .env 读取数据库账号，避免把密码写进脚本
load_env() {
  if [ -f "$ROOT/.env" ]; then
    set -a
    # shellcheck disable=SC1090
    . "$ROOT/.env"
    set +a
  fi
}

check_mysql() {
  if (exec 3<>/dev/tcp/127.0.0.1/3306) 2>/dev/null; then
    exec 3<&- 3>&-
    echo "  MySQL 3306 可达"
  else
    echo "  [警告] MySQL 3306 不可达，后端将无法连接数据库，请先启动 MySQL"
  fi
}

start_backend() {
  if running "$LOCAL_BACKEND_PORT"; then
    echo "  [后端] 已在运行，跳过"
    return 0
  fi
  echo "  [后端] 启动 Spring Boot (:$LOCAL_BACKEND_PORT)"
  if [ ! -f "$BACKEND_JAR" ]; then
    echo "    首次运行：打包后端 jar ..."
    if ! (cd "$ROOT/backend" && mvn -q -DskipTests package); then
      echo "    [失败] 后端打包失败，详见 Maven 输出"
      return 1
    fi
  fi
  load_env
  UPLOAD_DIR="$UPLOAD_DIR_ABS" LOG_PATH="$ROOT/backend/logs" SERVER_PORT="$LOCAL_BACKEND_PORT" \
    nohup java -jar "$BACKEND_JAR" > "$(log_file backend)" 2>&1 &
  echo $! > "$(pid_file backend)"
}

start_web() {
  local name="$1" dir="$2" port="$3"
  if running "$port"; then
    echo "  [$name] 已在运行，跳过"
    return 0
  fi
  echo "  [$name] 启动 (:$port)"
  (
    cd "$dir" || exit 1
    nohup npm run dev > "$(log_file "$name")" 2>&1 &
    echo $! > "$(pid_file "$name")"
  )
}

start_chat() {
  if running "$LOCAL_CHAT_PORT"; then
    echo "  [客服] 已在运行，跳过"
    return 0
  fi
  echo "  [客服] 启动 FastAPI (:$LOCAL_CHAT_PORT)"
  if [ ! -x "$CHAT_VENV/bin/python" ]; then
    echo "    首次运行：创建虚拟环境并安装依赖（约 1 分钟）"
    python3 -m venv "$CHAT_VENV" || return 1
    "$CHAT_VENV/bin/pip" install -q --upgrade pip || return 1
    "$CHAT_VENV/bin/pip" install -q -r "$ROOT/chat-service/requirements.txt" || return 1
  fi
  (
    cd "$ROOT" || exit 1
    PYTHONPATH="$ROOT/chat-service" BACKEND_URL="http://127.0.0.1:$LOCAL_BACKEND_PORT" \
      nohup "$CHAT_VENV/bin/python" -m uvicorn app.main:app \
        --host 0.0.0.0 --port "$LOCAL_CHAT_PORT" > "$(log_file chat)" 2>&1 &
    echo $! > "$(pid_file chat)"
  )
}

wait_ready() {
  local name="$1" url="$2" tries="${3:-90}"
  printf "  等待 %s 就绪" "$name"
  for ((i = 0; i < tries; i++)); do
    if curl -fsS -o /dev/null --max-time 2 "$url" 2>/dev/null; then
      echo " OK"
      return 0
    fi
    printf "."
    sleep 1
  done
  echo " 超时，请查看 $(log_file "${name%%[[:space:]]*}") 或直接 ./dev.sh logs"
  return 1
}

start() {
  echo "==> 检查前置依赖"
  check_mysql
  echo "==> [1/4] 后端"
  start_backend
  echo "==> [2/4] 商城前台"
  start_web shop "$ROOT/shop-web" "$LOCAL_SHOP_PORT"
  echo "==> [3/4] 管理后台"
  start_web admin "$ROOT/admin-web" "$LOCAL_ADMIN_PORT"
  echo "==> [4/4] 智能客服"
  start_chat

  echo ""
  wait_ready backend "http://127.0.0.1:$LOCAL_BACKEND_PORT/api/settings/public" 90 || true
  wait_ready shop "http://127.0.0.1:$LOCAL_SHOP_PORT" 30 || true
  wait_ready admin "http://127.0.0.1:$LOCAL_ADMIN_PORT" 30 || true
  wait_ready chat "http://127.0.0.1:$LOCAL_CHAT_PORT/chat-api/health" 30 || true

  echo ""
  echo "启动完成："
  echo "  商城前台  http://localhost:$LOCAL_SHOP_PORT   (手机号 + 验证码 123456)"
  echo "  管理后台  http://localhost:$LOCAL_ADMIN_PORT  (admin / admin123)"
  echo "  后端 API  http://localhost:$LOCAL_BACKEND_PORT/api"
  echo "  智能客服  http://localhost:$LOCAL_CHAT_PORT/chat-api/health"
}

stop_one() {
  local name="$1" port="$2"
  local pids=""
  if [ -f "$(pid_file "$name")" ]; then
    pids="$(cat "$(pid_file "$name")")"
  fi
  local port_pids
  port_pids="$(lsof -nP -iTCP:"$port" -sTCP:LISTEN -t 2>/dev/null || true)"
  pids="$pids $port_pids"

  local found=0 pid
  for pid in $pids; do
    if kill -0 "$pid" 2>/dev/null; then
      kill "$pid" 2>/dev/null || true
      found=1
    fi
  done
  rm -f "$(pid_file "$name")"
  if [ "$found" -eq 1 ]; then
    echo "  [$name] 已发送停止信号"
  else
    echo "  [$name] 未运行"
  fi
}

stop() {
  echo "==> 停止全部服务"
  stop_one shop "$LOCAL_SHOP_PORT"
  stop_one admin "$LOCAL_ADMIN_PORT"
  stop_one chat "$LOCAL_CHAT_PORT"
  stop_one backend "$LOCAL_BACKEND_PORT"
  sleep 2
  # 端口兜底：子进程（如 vite）可能没被父进程带走
  for port in "$LOCAL_BACKEND_PORT" "$LOCAL_SHOP_PORT" "$LOCAL_ADMIN_PORT" "$LOCAL_CHAT_PORT"; do
    local left
    left="$(lsof -nP -iTCP:"$port" -sTCP:LISTEN -t 2>/dev/null || true)"
    if [ -n "$left" ]; then
      echo "  [清理] 端口 $port 仍被占用，强制结束: $left"
      echo "$left" | xargs kill -9 2>/dev/null || true
    fi
  done
  echo "已停止"
}

status() {
  echo "服务状态："
  local item name port pid
  for item in "后端:$LOCAL_BACKEND_PORT" "商城前台:$LOCAL_SHOP_PORT" "管理后台:$LOCAL_ADMIN_PORT" "智能客服:$LOCAL_CHAT_PORT"; do
    name="${item%%:*}"
    port="${item##*:}"
    pid="$(port_pid "$port")"
    if [ -n "$pid" ]; then
      printf "  %-10s :%-5s 运行中 (PID %s)\n" "$name" "$port" "$pid"
    else
      printf "  %-10s :%-5s 未运行\n" "$name" "$port"
    fi
  done
}

show_logs() {
  case "${1:-backend}" in
    backend) tail -f "$(log_file backend)" ;;
    shop)    tail -f "$(log_file shop)" ;;
    admin)   tail -f "$(log_file admin)" ;;
    chat)    tail -f "$(log_file chat)" ;;
    *) echo "用法: $0 logs [backend|shop|admin|chat]"; return 1 ;;
  esac
}

case "${1:-start}" in
  start)   start ;;
  stop)    stop ;;
  restart) stop; sleep 2; start ;;
  status)  status ;;
  logs)    shift; show_logs "$@" ;;
  *) echo "用法: $0 {start|stop|restart|status|logs [backend|shop|admin|chat]}"; exit 1 ;;
esac
