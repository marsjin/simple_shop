"""接口访问日志中间件（纯 ASGI）。

用纯 ASGI 而非 BaseHTTPMiddleware，避免消费请求体后下游读不到内容。
记录方法、路径、状态码、耗时、traceId、调用方、查询串与请求/响应正文；
凭据字段与手机号脱敏，正文截断到 4000 字符，Authorization 不落日志。
traceId 从请求头 X-Trace-Id 透传（前端生成），并在下游调用后端时继续透传，
实现「前端 → 客服 → 后端」三段链路串联。
"""

from __future__ import annotations

import logging
import re
import time
import uuid
from typing import Any, Awaitable, Callable

from .logging_config import caller_var, trace_id_var

logger = logging.getLogger("chat.access")

CREDENTIAL_JSON = re.compile(
    r'("(?:password|oldPassword|newPassword|token|accessToken|refreshToken|code|smsCode|secret)"\s*:\s*")[^"]*(")',
    re.IGNORECASE,
)
CREDENTIAL_KV = re.compile(
    r"([?&](?:password|token|accessToken|refreshToken|code|smsCode|secret)=)[^&\s]*",
    re.IGNORECASE,
)
PHONE = re.compile(r"(1\d{2})\d{4}(\d{4})")
LOG_BODY_LIMIT = 4000

Message = dict[str, Any]
Receive = Callable[[], Awaitable[Message]]
Send = Callable[[Message], Awaitable[None]]


def mask(text: str) -> str:
    """与后端 ApiLogFilter 同口径：遮凭据字段与手机号，再截断。"""
    if not text:
        return ""
    masked = CREDENTIAL_JSON.sub(r"\1***\2", text)
    masked = CREDENTIAL_KV.sub(r"\1***", masked)
    masked = PHONE.sub(r"\1****\2", masked)
    return masked[:LOG_BODY_LIMIT]


def _decode(data: bytearray | bytes) -> str:
    return bytes(data).decode("utf-8", "replace")


class AccessLogMiddleware:
    def __init__(self, app: Callable[[dict, Receive, Send], Awaitable[None]]):
        self.app = app

    async def __call__(self, scope: dict, receive: Receive, send: Send) -> None:
        if scope["type"] != "http":
            await self.app(scope, receive, send)
            return

        headers = {
            key.decode("latin-1").lower(): value.decode("latin-1")
            for key, value in scope.get("headers", [])
        }
        trace_id = headers.get("x-trace-id") or uuid.uuid4().hex[:16]
        caller = headers.get("x-caller") or "h5"
        trace_token = trace_id_var.set(trace_id)
        caller_token = caller_var.set(caller)

        request_body = bytearray()
        response_body = bytearray()
        status = 500

        async def wrapped_receive() -> Message:
            message = await receive()
            if message["type"] == "http.request":
                request_body.extend(message.get("body") or b"")
            return message

        async def wrapped_send(message: Message) -> None:
            nonlocal status
            if message["type"] == "http.response.start":
                status = message["status"]
            elif message["type"] == "http.response.body":
                response_body.extend(message.get("body") or b"")
            await send(message)

        start = time.perf_counter()
        try:
            await self.app(scope, wrapped_receive, wrapped_send)
        finally:
            duration_ms = int((time.perf_counter() - start) * 1000)
            query = scope.get("query_string", b"").decode("utf-8", "replace")
            logger.info(
                "%s %s %s %dms caller=%s query=%s request=%s response=%s",
                scope.get("method", ""),
                scope.get("path", ""),
                status,
                duration_ms,
                caller,
                mask(query),
                mask(_decode(request_body)),
                mask(_decode(response_body)),
            )
            caller_var.reset(caller_token)
            trace_id_var.reset(trace_token)
