"""客服引擎日志配置：app.log / access.log 分离，traceId 与调用方贯穿全链路。

环境变量：
  LOG_LEVEL  日志级别，默认 INFO，生产可设 warn
  LOG_PATH   日志目录，默认 chat-service/logs
  HTTPX_LOG_LEVEL  httpx 依赖日志级别，默认 WARNING
"""

from __future__ import annotations

import logging
import os
from contextvars import ContextVar
from logging.handlers import RotatingFileHandler
from pathlib import Path

# 一次请求的上下文，由 ASGI 访问日志中间件写入，业务模块直接读取。
trace_id_var: ContextVar[str] = ContextVar("chat_trace_id", default="-")
caller_var: ContextVar[str] = ContextVar("chat_caller", default="h5")

LOG_FORMAT = (
    "%(asctime)s %(levelname)-5s [%(threadName)s] "
    "[traceId=%(trace_id)s caller=%(caller)s] %(name)s - %(message)s"
)
MAX_BYTES = 50 * 1024 * 1024
BACKUP_COUNT = 30


class ContextFilter(logging.Filter):
    """把当前请求的 traceId/caller 注入每条日志。"""

    def filter(self, record: logging.LogRecord) -> bool:
        record.trace_id = trace_id_var.get()
        record.caller = caller_var.get()
        return True


def setup_logging() -> None:
    """初始化 root（app.log）与 chat.access（access.log），可重复调用。"""
    if getattr(setup_logging, "_done", False):
        return

    level = os.getenv("LOG_LEVEL", "INFO").upper()
    log_dir = Path(
        os.getenv("LOG_PATH", str(Path(__file__).resolve().parents[1] / "logs"))
    )
    log_dir.mkdir(parents=True, exist_ok=True)

    formatter = logging.Formatter(LOG_FORMAT)
    context_filter = ContextFilter()

    root = logging.getLogger()
    root.setLevel(level)
    for handler in list(root.handlers):
        root.removeHandler(handler)

    console = logging.StreamHandler()
    console.setFormatter(formatter)
    console.addFilter(context_filter)
    root.addHandler(console)

    app_handler = RotatingFileHandler(
        log_dir / "app.log", maxBytes=MAX_BYTES, backupCount=BACKUP_COUNT, encoding="utf-8"
    )
    app_handler.setFormatter(formatter)
    app_handler.addFilter(context_filter)
    root.addHandler(app_handler)

    access_handler = RotatingFileHandler(
        log_dir / "access.log", maxBytes=MAX_BYTES, backupCount=BACKUP_COUNT, encoding="utf-8"
    )
    access_handler.setFormatter(formatter)
    access_handler.addFilter(context_filter)

    access = logging.getLogger("chat.access")
    access.setLevel(logging.INFO)
    access.propagate = False  # 只写 access.log + 控制台，不进 app.log
    access.addHandler(access_handler)
    access.addHandler(console)

    # 第三方库日志降噪
    logging.getLogger("httpx").setLevel(os.getenv("HTTPX_LOG_LEVEL", "WARNING"))
    logging.getLogger("httpcore").setLevel("WARNING")
    # 自带 access log 与自定义中间件重复，关闭
    logging.getLogger("uvicorn.access").disabled = True

    setup_logging._done = True  # type: ignore[attr-defined]
