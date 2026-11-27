#!/usr/bin/env bash
# ============================================================
# 极简商城 · 本地开发一键管理脚本
# 用法：
#   ./dev.sh start     启动全部服务（后端/前台/后台/智能客服）
#   ./dev.sh stop      停止全部服务
#   ./dev.sh restart   重启全部服务
#   ./dev.sh status    查看各服务运行状态
# 前置：JDK 21、Maven、Node 18+、Python3、本地 MySQL（simple_shop 库已初始化）
# 日志：/tmp/simpleshop-{backend,shop,admin,chat}.log
# ============================================================
set -e
cd "$(dirname "$0")"

BACKEND_PORT=8080
SHOP_PORT=5173
ADMIN_PORT=5174
CHAT_PORT=8000
CHAT_VENV="${CHAT_VENV:-/tmp/simpleshop-chat-venv}"
LOG_DIR=/tmp

start() {
  echo "==> [1/4] 启动后端 Spring Boot  (:$BACKEND_PORT)"
  nohup mvn -f backend/pom.xml spring-boot:run \
    > "$LOG_DIR/simpleshop-backend.log" 2>&1 &

  echo "==> [2/4] 启动商城前台 Vite     (:$SHOP_PORT)"
  nohup npm run dev --prefix shop-web \
    > "$LOG_DIR/simpleshop-shop.log" 2>&1 &

  echo "==> [3/4] 启动管理后台 Vite     (:$ADMIN_PORT)"
  nohup npm run dev --prefix admin-web \
    > "$LOG_DIR/simpleshop-admin.log" 2>&1 &

  echo "==> [4/4] 启动智能客服 FastAPI  (:$CHAT_PORT)"
  if [ ! -x "$CHAT_VENV/bin/python" ]; then
    echo "    首次运行：创建虚拟环境并安装依赖（约 1 分钟）"
    python3 -m venv "$CHAT_VENV"
    "$CHAT_VENV/bin/pip" install -q --upgrade pip
    "$CHAT_VENV/bin/pip" install -q -r chat-service/requirements.txt
  fi
  PYTHONPATH=chat-service BACKEND_URL="http://localhost:$BACKEND_PORT" \
    nohup "$CHAT_VENV/bin/python" -m uvicorn app.main:app \
      --host 0.0.0.0 --port "$CHAT_PORT" \
      > "$LOG_DIR/simpleshop-chat.log" 2>&1 &

  echo ""
  echo "全部服务已后台启动，日志见 $LOG_DIR/simpleshop-*.log"
  echo "等待后端编译就绪后访问："
  echo "  商城前台  http://localhost:$SHOP_PORT   (手机号 + 验证码 123456)"
  echo "  管理后台  http://localhost:$ADMIN_PORT  (admin / admin123)"
  echo "  后端 API  http://localhost:$BACKEND_PORT/api"
  echo "  智能客服  http://localhost:$CHAT_PORT/chat-api/health"
}

stop() {
  echo "==> 停止全部服务"
  lsof -ti:$BACKEND_PORT,$SHOP_PORT,$ADMIN_PORT,$CHAT_PORT 2>/dev/null | xargs kill 2>/dev/null || true
  sleep 2
  lsof -ti:$BACKEND_PORT,$SHOP_PORT,$ADMIN_PORT,$CHAT_PORT 2>/dev/null | xargs kill -9 2>/dev/null || true
  echo "已停止"
}

status() {
  for p in $BACKEND_PORT $SHOP_PORT $ADMIN_PORT $CHAT_PORT; do
    if lsof -iTCP:$p -sTCP:LISTEN >/dev/null 2>&1; then
      printf '  端口 %s : 运行中 ✓\n' "$p"
    else
      printf '  端口 %s : 未运行 ✗\n' "$p"
    fi
  done
}

case "${1:-start}" in
  start)   start ;;
  stop)    stop ;;
  restart) stop; sleep 2; start ;;
  status)  status ;;
  *) echo "用法: $0 {start|stop|restart|status}"; exit 1 ;;
esac
