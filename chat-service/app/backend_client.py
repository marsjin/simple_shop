"""后端只读客户端：透传用户 JWT、X-Caller 与链路 traceId，硬约束只读与顾客域。

安全边界（代码级，不依赖提示词）：
  - 只允许 GET，绑定表里出现 POST/PUT/DELETE 一律拒绝执行
  - 顾客侧禁止调用 /api/admin/ 下的任何端点
  - 不解析、不存储 JWT，仅原样转发；身份校验仍由 Spring Boot 完成
  - 不把后端错误详情拼进用户回复，只触发 handoff
  - 透传当前请求的 X-Trace-Id，让客服与后端日志用同一个链路 ID 串联
"""

from __future__ import annotations

import logging
import time
from typing import Any

import httpx

from .config import BACKEND_URL
from .logging_config import trace_id_var

logger = logging.getLogger(__name__)


class BackendError(Exception):
    def __init__(self, message: str, status: int | None = None):
        super().__init__(message)
        self.status = status


def assert_read_only(method: str, path: str) -> tuple[str, str]:
    """执行前强制校验，任何写操作与后台端点都在这一层被拦下。"""
    verb = method.strip().upper()
    if verb != "GET":
        raise BackendError("客服服务只允许调用只读接口")
    safe_path = path.strip()
    if "/api/admin/" in safe_path:
        raise BackendError("顾客侧客服不得调用管理端接口")
    if not safe_path.startswith("/api/"):
        raise BackendError("非法接口路径")
    return verb, safe_path


class BackendClient:
    def __init__(
        self,
        base_url: str = BACKEND_URL,
        timeout: float = 5.0,
        transport: httpx.AsyncBaseTransport | None = None,
    ):
        self._client = httpx.AsyncClient(
            base_url=base_url, timeout=timeout, transport=transport
        )

    async def aclose(self) -> None:
        await self._client.aclose()

    async def get(self, path: str, token: str | None = None) -> Any:
        _, safe_path = assert_read_only("GET", path)
        trace_id = trace_id_var.get()
        headers = {"Accept": "application/json", "X-Caller": "chatbot"}
        # 把客服侧链路 ID 继续透传给后端，两段日志可用同一个 traceId 串联。
        if trace_id and trace_id != "-":
            headers["X-Trace-Id"] = trace_id
        if token:
            headers["Authorization"] = token

        start = time.perf_counter()
        try:
            response = await self._client.get(safe_path, headers=headers)
        except httpx.HTTPError as exc:
            logger.error("后端调用失败 GET %s %dms error=%s", safe_path,
                         int((time.perf_counter() - start) * 1000), exc)
            raise BackendError("后端服务暂时不可用") from exc

        duration_ms = int((time.perf_counter() - start) * 1000)
        if response.status_code in (401, 403):
            logger.warning("后端鉴权失败 GET %s %dms status=%s", safe_path, duration_ms, response.status_code)
            raise BackendError("登录状态已失效", status=response.status_code)
        if response.status_code >= 400:
            logger.warning("后端调用异常 GET %s %dms status=%s", safe_path, duration_ms, response.status_code)
            raise BackendError("查询失败", status=response.status_code)

        try:
            body = response.json()
        except ValueError as exc:
            raise BackendError("后端响应格式异常") from exc
        if not isinstance(body, dict):
            raise BackendError("后端响应格式异常")
        # Spring Boot Result：code=0 成功，data 为业务载荷。
        # 鉴权失败走业务码而非 HTTP 状态码（HTTP 恒为 200），
        # 必须把 401/403 映射到 status，渲染层才能给出登录引导而非假数据。
        code = body.get("code")
        if code != 0:
            logger.warning("后端业务失败 GET %s %dms code=%s msg=%s",
                           safe_path, duration_ms, code, str(body.get("msg") or "")[:100])
            try:
                auth_status = int(code)
            except (TypeError, ValueError):
                auth_status = None
            raise BackendError(
                str(body.get("msg") or "查询失败"),
                status=auth_status if auth_status in (401, 403) else None,
            )
        logger.info("后端调用成功 GET %s %dms status=%s", safe_path, duration_ms, response.status_code)
        return body.get("data")
