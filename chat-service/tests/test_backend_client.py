"""BackendClient 的状态码映射测试。

后端 Result 用业务码表达鉴权失败（HTTP 恒为 200），
渲染层依赖 BackendError.status 判断是否引导重新登录。
"""

from __future__ import annotations

import json
import unittest

import httpx

from app.backend_client import BackendClient, BackendError
from app.logging_config import trace_id_var


def _client_with(body: dict, http_status: int = 200) -> BackendClient:
    def handler(request: httpx.Request) -> httpx.Response:
        return httpx.Response(
            http_status,
            json=body,
            headers={"Content-Type": "application/json"},
        )

    return BackendClient(
        base_url="http://backend.test",
        transport=httpx.MockTransport(handler),
    )


class BackendClientStatusTests(unittest.IsolatedAsyncioTestCase):
    async def test_business_401_maps_to_auth_status(self) -> None:
        client = _client_with({"code": 401, "msg": "登录已过期", "data": None})
        with self.assertRaises(BackendError) as ctx:
            await client.get("/api/orders/1")
        self.assertEqual(ctx.exception.status, 401)

    async def test_business_403_maps_to_auth_status(self) -> None:
        client = _client_with({"code": 403, "msg": "无权限", "data": None})
        with self.assertRaises(BackendError) as ctx:
            await client.get("/api/orders/1")
        self.assertEqual(ctx.exception.status, 403)

    async def test_business_400_does_not_trigger_login_hint(self) -> None:
        client = _client_with({"code": 400, "msg": "订单不存在", "data": None})
        with self.assertRaises(BackendError) as ctx:
            await client.get("/api/orders/1")
        self.assertIsNone(ctx.exception.status)

    async def test_http_401_still_maps_to_auth_status(self) -> None:
        client = _client_with({"error": "unauthorized"}, http_status=401)
        with self.assertRaises(BackendError) as ctx:
            await client.get("/api/orders/1")
        self.assertEqual(ctx.exception.status, 401)

    async def test_success_returns_data(self) -> None:
        client = _client_with({"code": 0, "msg": "ok", "data": {"status": 2}})
        data = await client.get("/api/orders/1")
        self.assertEqual(data, {"status": 2})

    async def test_auth_header_and_caller_are_forwarded(self) -> None:
        seen: dict[str, str] = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen.update(
                {
                    "authorization": request.headers.get("Authorization", ""),
                    "caller": request.headers.get("X-Caller", ""),
                }
            )
            return httpx.Response(
                200, json={"code": 0, "msg": "ok", "data": None}
            )

        client = BackendClient(
            base_url="http://backend.test", transport=httpx.MockTransport(handler)
        )
        await client.get("/api/user/profile", token="Bearer test-token")
        self.assertEqual(seen["authorization"], "Bearer test-token")
        self.assertEqual(seen["caller"], "chatbot")

    async def test_trace_id_is_forwarded_to_backend(self) -> None:
        seen: dict[str, str] = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["trace"] = request.headers.get("X-Trace-Id", "")
            return httpx.Response(
                200, json={"code": 0, "msg": "ok", "data": None}
            )

        token = trace_id_var.set("chain-abc123")
        try:
            client = BackendClient(
                base_url="http://backend.test", transport=httpx.MockTransport(handler)
            )
            await client.get("/api/user/profile")
        finally:
            trace_id_var.reset(token)
        self.assertEqual(seen["trace"], "chain-abc123")

    async def test_placeholder_trace_id_is_not_forwarded(self) -> None:
        seen: dict[str, str] = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["trace"] = request.headers.get("X-Trace-Id", "")
            return httpx.Response(
                200, json={"code": 0, "msg": "ok", "data": None}
            )

        token = trace_id_var.set("-")
        try:
            client = BackendClient(
                base_url="http://backend.test", transport=httpx.MockTransport(handler)
            )
            await client.get("/api/user/profile")
        finally:
            trace_id_var.reset(token)
        self.assertEqual(seen["trace"], "")


if __name__ == "__main__":
    unittest.main()
