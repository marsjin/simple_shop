"""阶段 2 验收：动态取数、渲染规则、fallback/handoff 与只读安全边界。"""

from __future__ import annotations

import json
import sys
import unittest
from pathlib import Path

import httpx

SERVICE_ROOT = Path(__file__).resolve().parents[1]
KNOWLEDGE_ROOT = SERVICE_ROOT.parent / "docs" / "chatbot"
sys.path.insert(0, str(SERVICE_ROOT))

from app.backend_client import BackendClient, BackendError, assert_read_only  # noqa: E402
from app.config import BINDINGS_FILE  # noqa: E402
from app.renderer import Renderer  # noqa: E402


class FakeClient:
    """只实现 get，模拟后端 Result 解包后的 data。"""

    def __init__(self, responses: dict | None = None):
        self.responses = responses or {}
        self.calls: list[tuple[str, str | None]] = []

    async def get(self, path: str, token: str | None = None):
        self.calls.append((path, token))
        if path not in self.responses:
            raise BackendError("mock: not found")
        return self.responses[path]


class RendererTest(unittest.IsolatedAsyncioTestCase):
    def setUp(self) -> None:
        self.bindings = json.loads(BINDINGS_FILE.read_text(encoding="utf-8"))
        entries = []
        for filename in ("customer.json", "admin.json"):
            path = KNOWLEDGE_ROOT / "knowledge" / filename
            entries.extend(json.loads(path.read_text(encoding="utf-8"))["entries"])
        self.entries = {entry["id"]: entry for entry in entries}

    def renderer(self, client: FakeClient) -> Renderer:
        return Renderer(self.bindings, client)

    async def test_freight_rule_three_branches(self) -> None:
        cases = [
            (0, "全店包邮"),
            (1, "固定运费 8.00 元"),
            (2, "满 99.00 元包邮，未满收 8.00 元"),
        ]
        for kind, expected in cases:
            with self.subTest(freightType=kind):
                client = FakeClient(
                    {
                        "/api/settings/public": {
                            "freightType": kind,
                            "freightFixed": 8,
                            "freightFreeThreshold": 99,
                        }
                    }
                )
                result = await self.renderer(client).render(self.entries["C-PAY-002"])
                self.assertTrue(result.rendered)
                self.assertIn(expected, result.reply)

    async def test_auto_complete_days_from_public_settings(self) -> None:
        client = FakeClient({"/api/settings/public": {"autoCompleteDays": 7}})
        result = await self.renderer(client).render(self.entries["C-ORD-004"])
        self.assertIn("发货 7 天后", result.reply)
        self.assertNotIn("{", result.reply)

    async def test_empty_service_contact_uses_fallback(self) -> None:
        client = FakeClient({"/api/settings/public": {"serviceContact": ""}})
        result = await self.renderer(client).render(self.entries["C-SHOP-001"])
        self.assertIn("请联系店主处理", result.reply)
        self.assertNotIn("service_contact", result.reply)
        self.assertTrue(result.rendered)

    async def test_fetch_error_uses_fallback(self) -> None:
        client = FakeClient({})
        result = await self.renderer(client).render(self.entries["C-PAY-004"])
        self.assertTrue(result.rendered)
        self.assertIn("30 分钟", result.reply)
        self.assertIn("pay_timeout_minutes", result.used_fallback)

    async def test_order_status_and_hint(self) -> None:
        client = FakeClient(
            {
                "/api/orders/202611180001": {
                    "status": 3,
                    "goodsAmount": 12.5,
                    "freightAmount": 0,
                    "payAmount": 12.5,
                    "trackingCompany": "顺丰",
                    "trackingNo": "SF123456",
                }
            }
        )
        result = await self.renderer(client).render(
            self.entries["C-ORD-001"],
            context={"orderNo": "202611180001"},
            token="Bearer user-token",
        )
        self.assertTrue(result.rendered)
        self.assertIn("当前状态：已发货", result.reply)
        self.assertIn("查看物流", result.reply)
        self.assertEqual(client.calls[0], ("/api/orders/202611180001", "Bearer user-token"))

    async def test_tracking_and_amount(self) -> None:
        payload = {
            "status": 3,
            "goodsAmount": 25.5,
            "freightAmount": 5,
            "payAmount": 30.5,
            "trackingCompany": "中通",
            "trackingNo": "ZT888",
        }
        client = FakeClient({"/api/orders/202611240003": payload})
        renderer = self.renderer(client)
        context = {"orderNo": "202611240003"}

        tracking = await renderer.render(self.entries["C-ORD-002"], context=context)
        self.assertIn("中通 ZT888", tracking.reply)

        amount = await renderer.render(self.entries["C-ORD-005"], context=context)
        self.assertIn("商品 25.5 元", amount.reply)
        self.assertIn("运费 5 元", amount.reply)
        self.assertIn("合计 30.5 元", amount.reply)

    async def test_order_number_from_message(self) -> None:
        context = Renderer.prepare_context("帮我查订单 202611240003 到哪了")
        self.assertEqual(context["orderNo"], "202611240003")
        # 真实订单号为 20 位（yyyyMMddHHmmss + 6 位序列号）。
        context = Renderer.prepare_context("查一下订单 20261126183119616635")
        self.assertEqual(context["orderNo"], "20261126183119616635")
        context = Renderer.prepare_context("订单进度", {"orderNo": "202611180001"})
        self.assertEqual(context["orderNo"], "202611180001")

    async def test_order_number_length_boundaries(self) -> None:
        # 不足 12 位或超过 20 位的数字串不应被误识别为订单号。
        self.assertNotIn("orderNo", Renderer.prepare_context("订单 12345678901 到哪了"))
        self.assertNotIn(
            "orderNo", Renderer.prepare_context("订单 123456789012345678901 到哪了")
        )

    async def test_missing_order_no_triggers_handoff(self) -> None:
        client = FakeClient({})
        result = await self.renderer(client).render(self.entries["C-ORD-001"])
        self.assertFalse(result.rendered)
        self.assertTrue(result.handoff)
        self.assertEqual(result.handoffReason, "实时数据不可用")

    async def test_no_fallback_triggers_handoff(self) -> None:
        client = FakeClient({})
        result = await self.renderer(client).render(self.entries["C-PROD-002"])
        self.assertFalse(result.rendered)
        self.assertTrue(result.handoff)
        self.assertNotIn("{", result.reply)

    async def test_single_spec_product_renders_default_spec(self) -> None:
        """specType=0 的商品 SKU specText 为空，应按前端文案渲染为「默认规格」。"""
        payload = {
            "name": "桂花乌龙 50g",
            "specType": 0,
            "skus": [{"specText": "", "price": 68.0, "stock": 20}],
        }
        client = FakeClient({"/api/products/1045": payload})
        result = await self.renderer(client).render(
            self.entries["C-PROD-002"], context={"productId": 1045}
        )
        self.assertTrue(result.rendered)
        self.assertFalse(result.handoff)
        self.assertEqual(result.missing, [])
        self.assertIn("桂花乌龙 50g", result.reply)
        self.assertIn("默认规格", result.reply)
        self.assertNotIn("{", result.reply)

    async def test_multi_spec_product_renders_all_specs(self) -> None:
        payload = {
            "name": "大豆蜡旅行蜡烛 60g",
            "specType": 1,
            "skus": [
                {"specText": "白茶", "price": 39.0, "stock": 2},
                {"specText": "鼠尾草", "price": 39.0, "stock": 5},
            ],
        }
        client = FakeClient({"/api/products/1005": payload})
        result = await self.renderer(client).render(
            self.entries["C-PROD-002"], context={"productId": "1005"}
        )
        self.assertTrue(result.rendered)
        self.assertIn("白茶、鼠尾草", result.reply)

    async def test_product_id_replaces_path_placeholder(self) -> None:
        """{id} 占位符必须用 context.productId 替换，不能发出字面量路径。"""
        payload = {
            "name": "全麦面包",
            "skus": [
                {"specText": "大", "price": 12.0, "stock": 8},
                {"specText": "小", "price": 8.0, "stock": 3},
            ],
        }
        client = FakeClient({"/api/products/42": payload})
        result = await self.renderer(client).render(
            self.entries["C-PROD-003"], context={"productId": "42"}
        )
        self.assertTrue(result.rendered)
        self.assertIn("3 件", result.reply)  # 未指定规格取最低价 SKU 的库存
        self.assertEqual(client.calls[0][0], "/api/products/42")
        self.assertNotIn("{", result.reply)

    async def test_build_path_missing_value_returns_none(self) -> None:
        self.assertIsNone(Renderer.build_path("/api/products/{id}", {}))
        self.assertIsNone(Renderer.build_path("/api/orders/{orderNo}", {}))
        self.assertEqual(
            Renderer.build_path("/api/orders/{orderNo}", {"orderNo": "202611180001"}),
            "/api/orders/202611180001",
        )
        self.assertEqual(Renderer.build_path("/api/addresses", {}), "/api/addresses")

    async def test_401_does_not_use_fallback(self) -> None:
        """登录态失效必须标记 needLogin，不能拼出 0.00 元这类假数据。"""
        class UnauthorizedClient:
            async def get(self, path: str, token: str | None = None):
                raise BackendError("登录状态已失效", status=401)

        result = await self.renderer(UnauthorizedClient()).render(
            self.entries["C-ORD-005"], context={"orderNo": "202611180001"}
        )
        self.assertTrue(result.needLogin)
        self.assertFalse(result.rendered)
        self.assertNotIn("0.00", result.reply)

    async def test_product_list_pagination_shape(self) -> None:
        client = FakeClient(
            {
                "/api/products?page=1&size=20": {
                    "total": 30,
                    "list": [{"name": "面包"}, {"name": "咖啡"}],
                }
            }
        )
        result = await self.renderer(client).render(self.entries["C-PROD-001"])
        self.assertIn("共 30 件", result.reply)
        self.assertTrue(result.rendered)

    async def test_address_count(self) -> None:
        client = FakeClient({"/api/addresses": [{"id": 1}, {"id": 2}, {"id": 3}]})
        result = await self.renderer(client).render(self.entries["C-USER-002"])
        self.assertIn("已保存 3 条", result.reply)

    def test_read_only_guard(self) -> None:
        with self.assertRaises(BackendError):
            assert_read_only("POST", "/api/orders/preview")
        with self.assertRaises(BackendError):
            assert_read_only("GET", "/api/admin/orders/status-counts")
        with self.assertRaises(BackendError):
            assert_read_only("GET", "http://evil.example/api/orders")
        self.assertEqual(
            assert_read_only("GET", "/api/orders/202611180001"),
            ("GET", "/api/orders/202611180001"),
        )


class BackendClientContractTest(unittest.IsolatedAsyncioTestCase):
    async def test_jwt_and_caller_header_forwarded(self) -> None:
        seen: dict[str, str | None] = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["authorization"] = request.headers.get("authorization")
            seen["x-caller"] = request.headers.get("x-caller")
            return httpx.Response(200, json={"code": 0, "msg": "ok", "data": {"ok": True}})

        client = BackendClient(base_url="http://test", timeout=1)
        await client._client.aclose()
        client._client = httpx.AsyncClient(
            base_url="http://test", transport=httpx.MockTransport(handler)
        )
        data = await client.get("/api/settings/public", token="Bearer abc")
        await client.aclose()

        self.assertEqual(data, {"ok": True})
        self.assertEqual(seen["authorization"], "Bearer abc")
        self.assertEqual(seen["x-caller"], "chatbot")

    async def test_business_error_is_not_swallowed(self) -> None:
        def handler(_request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"code": 400, "msg": "内部错误", "data": None})

        client = BackendClient(base_url="http://test", timeout=1)
        await client._client.aclose()
        client._client = httpx.AsyncClient(
            base_url="http://test", transport=httpx.MockTransport(handler)
        )
        with self.assertRaises(BackendError):
            await client.get("/api/settings/public")
        await client.aclose()


if __name__ == "__main__":
    unittest.main()
