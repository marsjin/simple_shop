"""message 接口级行为：裸订单号兜底、登录引导与既有问法的优先级。"""

from __future__ import annotations

import sys
import unittest
from pathlib import Path

SERVICE_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(SERVICE_ROOT))

from app.main import app  # noqa: E402


ORDER_NO = "20261126183119616635"


class FakeBackend:
    def __init__(self, payload: dict | None = None):
        self.payload = payload or {"orderNo": ORDER_NO, "status": 3}
        self.calls: list[str] = []

    async def get(self, path: str, token: str | None = None):
        self.calls.append(path)
        return self.payload

    async def aclose(self) -> None:
        return None


class MappingBackend:
    """按路径返回不同载荷，用于覆盖多条业务查询链路。"""

    def __init__(self, routes: dict[str, dict]):
        self.routes = routes
        self.calls: list[str] = []

    async def get(self, path: str, token: str | None = None):
        self.calls.append(path)
        if path not in self.routes:
            raise KeyError(path)
        return self.routes[path]

    async def aclose(self) -> None:
        return None


ORDER_LIST = {
    "total": 3,
    "list": [
        {
            "orderNo": "202612010001",
            "status": 0,
            "items": [{"productName": "咖啡豆", "quantity": 1}],
        },
        {
            "orderNo": "202612010002",
            "status": 2,
            "items": [{"productName": "香薰蜡烛", "quantity": 2}],
        },
        {"orderNo": "202612010003", "status": 5, "items": []},
    ],
}


class MessageApiTest(unittest.TestCase):
    def _post(self, backend, message: str, auth: bool = True):
        return self._post_with_context(backend, message, {}, auth)

    def _post_with_context(self, backend, message: str, context: dict, auth: bool = True):
        from fastapi.testclient import TestClient

        with TestClient(app) as client:
            app.state.backend = backend
            headers = {"Authorization": "Bearer test-token"} if auth else {}
            return client.post(
                "/chat-api/message", headers=headers,
                json={"message": message, "context": context},
            )

    def test_bare_order_number_routes_to_order_progress(self) -> None:
        from fastapi.testclient import TestClient

        backend = FakeBackend()
        with TestClient(app) as client:
            app.state.backend = backend
            resp = client.post(
                "/chat-api/message",
                headers={"Authorization": "Bearer test-token"},
                json={"message": f"订单号 {ORDER_NO}", "context": {}},
            )
        body = resp.json()
        self.assertEqual(resp.status_code, 200)
        self.assertEqual(body["matchedId"], "C-ORD-001")
        self.assertIsNone(body["score"])  # 无问法可打分，不伪造匹配分
        self.assertTrue(body["rendered"])
        self.assertIn(ORDER_NO, body["reply"])
        self.assertIn("已发货", body["reply"])
        self.assertIn(f"/api/orders/{ORDER_NO}", backend.calls)

    def test_anonymous_bare_order_number_prompts_login_without_backend_call(self) -> None:
        from fastapi.testclient import TestClient

        backend = FakeBackend()
        with TestClient(app) as client:
            app.state.backend = backend
            resp = client.post(
                "/chat-api/message",
                json={"message": f"订单号 {ORDER_NO}", "context": {}},
            )
        body = resp.json()
        self.assertEqual(resp.status_code, 200)
        self.assertTrue(body["needLogin"])
        self.assertIsNone(body["matchedId"])
        self.assertEqual(backend.calls, [])

    def test_explicit_question_keeps_real_match_score(self) -> None:
        from fastapi.testclient import TestClient

        backend = FakeBackend()
        with TestClient(app) as client:
            app.state.backend = backend
            resp = client.post(
                "/chat-api/message",
                headers={"Authorization": "Bearer test-token"},
                json={"message": f"帮我查订单 {ORDER_NO} 的进度", "context": {}},
            )
        body = resp.json()
        self.assertEqual(body["matchedId"], "C-ORD-001")
        self.assertIsNotNone(body["score"])
        self.assertGreater(body["score"], 0)

    def test_unrelated_message_still_hands_off(self) -> None:
        from fastapi.testclient import TestClient

        backend = FakeBackend()
        with TestClient(app) as client:
            app.state.backend = backend
            resp = client.post(
                "/chat-api/message",
                json={"message": "今天天气怎么样啊", "context": {}},
            )
        body = resp.json()
        self.assertTrue(body["handoff"])
        self.assertEqual(body["handoffReason"], "未匹配到相关问题")
        self.assertEqual(backend.calls, [])

    def test_category_list_query(self) -> None:
        backend = MappingBackend({
            "/api/categories": [
                {"id": 1, "name": "手冲咖啡"},
                {"id": 2, "name": "香氛蜡烛"},
            ]
        })
        body = self._post(backend, "有哪些商品分类", auth=False).json()
        self.assertEqual(body["matchedId"], "C-SHOP-004")
        self.assertTrue(body["rendered"])
        self.assertIn("2 个", body["reply"])
        self.assertIn("手冲咖啡、香氛蜡烛", body["reply"])
        self.assertEqual(backend.calls, ["/api/categories"])

    def test_order_list_query(self) -> None:
        backend = MappingBackend({"/api/orders?page=1&size=20": ORDER_LIST})
        body = self._post(backend, "我有几笔订单").json()
        self.assertEqual(body["matchedId"], "C-ORD-006")
        self.assertTrue(body["rendered"])
        self.assertIn("共有 3 笔订单", body["reply"])
        self.assertIn("待付款 1 笔、待发货 1 笔", body["reply"])
        self.assertIn("202612010001（待付款）", body["reply"])

    def test_pending_and_to_ship_query(self) -> None:
        backend = MappingBackend({"/api/orders?page=1&size=20": ORDER_LIST})
        body = self._post(backend, "待付款/待发货订单有哪些").json()
        self.assertEqual(body["matchedId"], "C-ORD-007")
        self.assertIn("待付款：咖啡豆", body["reply"])
        self.assertIn("待发货：香薰蜡烛", body["reply"])

    def test_history_order_query(self) -> None:
        backend = MappingBackend({"/api/orders?page=1&size=20": ORDER_LIST})
        body = self._post(backend, "历史订单").json()
        self.assertEqual(body["matchedId"], "C-ORD-006")
        self.assertTrue(body["rendered"])

    def test_cart_query(self) -> None:
        backend = MappingBackend({
            "/api/cart": {
                "count": 2,
                "items": [{"productName": "咖啡豆", "specText": "中度烘焙", "quantity": 2}],
            }
        })
        body = self._post(backend, "购物车里有什么").json()
        self.assertEqual(body["matchedId"], "C-CART-001")
        self.assertIn("2 件商品", body["reply"])
        self.assertIn("咖啡豆（中度烘焙） × 2", body["reply"])

    def test_profile_query_masks_phone(self) -> None:
        backend = MappingBackend({
            "/api/user/profile": {"nickname": "林小满", "phone": "13800001111"}
        })
        body = self._post(backend, "我的账号信息").json()
        self.assertEqual(body["matchedId"], "C-USER-004")
        self.assertIn("林小满", body["reply"])
        self.assertIn("138****1111", body["reply"])
        self.assertNotIn("13800001111", body["reply"])

    def test_category_products_query(self) -> None:
        backend = MappingBackend({
            "/api/categories": [
                {"id": 2101, "name": "咖啡豆"},
                {"id": 2104, "name": "香氛蜡烛"},
            ],
            "/api/products?categoryId=2101&page=1&size=20": {
                "total": 2,
                "list": [{"name": "云南日晒小粒咖啡豆 250g"}, {"name": "挂耳咖啡"}],
            },
        })
        body = self._post(backend, "咖啡豆分类下有哪些商品", auth=False).json()
        self.assertEqual(body["matchedId"], "C-SHOP-005")
        self.assertTrue(body["rendered"])
        self.assertIn("「咖啡豆」分类下在售商品共 2 件", body["reply"])
        self.assertIn("云南日晒小粒咖啡豆 250g、挂耳咖啡", body["reply"])
        self.assertEqual(backend.calls, [
            "/api/categories",
            "/api/products?categoryId=2101&page=1&size=20",
        ])

    def test_category_products_without_name_uses_guidance(self) -> None:
        backend = MappingBackend({
            "/api/categories": [{"id": 2101, "name": "咖啡豆"}]
        })
        body = self._post(backend, "分类下有哪些商品", auth=False).json()
        self.assertEqual(body["matchedId"], "C-SHOP-005")
        self.assertIn("请在问题里写明分类名称", body["reply"])
        self.assertEqual(backend.calls, ["/api/categories"])  # 未解析出 ID 就不打商品接口

    def test_category_name_with_space_or_reordered_phrase(self) -> None:
        for question in ("手冲咖啡 分类有哪些商品", "分类手冲咖啡 有哪些商品"):
            with self.subTest(question=question):
                backend = MappingBackend({
                    "/api/categories": [{"id": 2001, "name": "手冲咖啡"}],
                    "/api/products?categoryId=2001&page=1&size=20": {
                        "total": 1,
                        "list": [{"name": "手冲入门礼盒（豆+滤杯+滤纸）"}],
                    },
                })
                body = self._post(backend, question, auth=False).json()
                self.assertEqual(body["matchedId"], "C-SHOP-005")
                self.assertIn("「手冲咖啡」分类下在售商品共 1 件", body["reply"])
                self.assertIn("手冲入门礼盒", body["reply"])

    def test_category_list_follow_up_uses_first_category_name(self) -> None:
        backend = MappingBackend({
            "/api/categories": [
                {"id": 1, "name": "手冲咖啡"},
                {"id": 2, "name": "香氛蜡烛"},
            ]
        })
        body = self._post(backend, "有哪些商品分类", auth=False).json()
        self.assertEqual(body["quickReplies"][0], "手冲咖啡分类下有哪些商品")
        self.assertEqual(body["quickReplyContexts"][0], {})
        self.assertEqual(len(body["quickReplies"]), len(body["quickReplyContexts"]))

    def test_category_products_follow_up_carries_product_id(self) -> None:
        backend = MappingBackend({
            "/api/categories": [{"id": 2101, "name": "咖啡豆"}],
            "/api/products?categoryId=2101&page=1&size=20": {
                "total": 1,
                "list": [{"id": 1005, "name": "云南日晒小粒咖啡豆 250g"}],
            },
        })
        body = self._post(backend, "咖啡豆分类下有哪些商品", auth=False).json()
        self.assertEqual(body["quickReplies"][0], "云南日晒小粒咖啡豆 250g还有货吗？")
        self.assertEqual(body["quickReplyContexts"][0], {"productId": 1005})
        self.assertTrue(any("有哪些商品分类" in q for q in body["quickReplies"]))

    def test_follow_up_question_with_carried_context_queries_stock(self) -> None:
        backend = MappingBackend({
            "/api/products/1005": {
                "id": 1005,
                "name": "云南日晒小粒咖啡豆 250g",
                "price": 68.0,
                "stock": 20,
                "specType": 0,
                "specOptions": [],
                "skus": [{"specText": "", "price": 68.0, "stock": 20}],
            }
        })
        body = self._post_with_context(
            backend, "云南日晒小粒咖啡豆 250g还有货吗？", {"productId": 1005}, auth=False,
        ).json()
        self.assertEqual(body["matchedId"], "C-PROD-003")
        self.assertTrue(body["rendered"])
        self.assertIn("库存 20 件", body["reply"])
        self.assertEqual(backend.calls, ["/api/products/1005"])

    def test_follow_up_falls_back_when_fact_missing(self) -> None:
        backend = MappingBackend({
            "/api/categories": [{"id": 2101, "name": "咖啡豆"}],
            "/api/products?categoryId=2101&page=1&size=20": {
                "total": 1,
                "list": [{"name": "无 ID 的展示商品"}],
            },
        })
        body = self._post(backend, "咖啡豆分类下有哪些商品", auth=False).json()
        # 事实不足时跳过带商品名的推荐，再用固定列表补足到 4 条。
        self.assertNotIn("无 ID 的展示商品还有货吗？", body["quickReplies"])
        self.assertEqual(len(body["quickReplies"]), 4)
        self.assertEqual(body["quickReplies"][0], "有哪些商品分类？")
        self.assertEqual(body["quickReplyContexts"][0], {})

    def test_anonymous_order_follow_ups_exclude_user_entries(self) -> None:
        backend = FakeBackend()
        body = self._post(backend, "我的订单到哪一步了", auth=False).json()
        self.assertTrue(body["needLogin"])
        self.assertNotIn("怎么查物流单号？", body["quickReplies"])
        self.assertEqual(body["quickReplies"][0], "怎么付款？支持微信还是支付宝？")


if __name__ == "__main__":
    unittest.main()
