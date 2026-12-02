"""阶段 1 验收：39 条标准问法 + 全量 aliases 必须命中自己。

只依赖标准库，直接运行：
    python3 -m unittest discover -s chat-service/tests -v
"""

from __future__ import annotations

import json
import sys
import unittest
from pathlib import Path

SERVICE_ROOT = Path(__file__).resolve().parents[1]
KNOWLEDGE_ROOT = SERVICE_ROOT.parent / "docs" / "chatbot"
sys.path.insert(0, str(SERVICE_ROOT))

from app.matcher import Matcher, normalize, phrase_score  # noqa: E402


class MatcherTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.entries: list[dict] = []
        for filename in ("customer.json", "admin.json"):
            path = KNOWLEDGE_ROOT / "knowledge" / filename
            cls.entries.extend(json.loads(path.read_text(encoding="utf-8"))["entries"])
        cls.by_id = {entry["id"]: entry for entry in cls.entries}
        cls.matcher = Matcher(cls.entries, threshold=55)

    def test_catalog_integrity(self) -> None:
        self.assertEqual(len(self.entries), 45)
        self.assertEqual(len(self.by_id), 45)
        domains = {}
        for entry in self.entries:
            domains[entry["domain"]] = domains.get(entry["domain"], 0) + 1
        self.assertEqual(domains, {"customer": 29, "admin": 16})

    def test_every_question_matches_itself(self) -> None:
        failures = []
        for entry in self.entries:
            result = self.matcher.match(entry["question"], domain=entry["domain"])
            if result is None or result.entry["id"] != entry["id"]:
                failures.append(
                    f"{entry['id']} question={entry['question']!r} -> "
                    f"{result.entry['id'] if result else 'MISS'} "
                    f"({result.score if result else 0})"
                )
        self.assertEqual(failures, [], "标准问法未命中自身：\n" + "\n".join(failures))

    def test_every_alias_matches_itself(self) -> None:
        failures = []
        alias_count = 0
        for entry in self.entries:
            for alias in entry.get("aliases") or []:
                alias_count += 1
                result = self.matcher.match(alias, domain=entry["domain"])
                if result is None or result.entry["id"] != entry["id"]:
                    failures.append(
                        f"{entry['id']} alias={alias!r} -> "
                        f"{result.entry['id'] if result else 'MISS'} "
                        f"({result.score if result else 0})"
                    )
        self.assertGreater(alias_count, 100)
        self.assertEqual(failures, [], "别名未命中自身：\n" + "\n".join(failures))

    def test_domain_isolation(self) -> None:
        customer = self.matcher.match("取消申请", domain="customer")
        admin = self.matcher.match("取消申请", domain="admin")
        self.assertIsNotNone(customer)
        self.assertIsNotNone(admin)
        self.assertEqual(customer.entry["id"], "C-AFTER-003")
        self.assertEqual(admin.entry["id"], "A-ORDER-004")

        customer_contact = self.matcher.match("联系方式", domain="customer")
        admin_contact = self.matcher.match("联系方式", domain="admin")
        self.assertEqual(customer_contact.entry["id"], "C-SHOP-001")
        self.assertEqual(admin_contact.entry["id"], "A-SETTING-003")

    def test_auth_filter(self) -> None:
        question = "我的订单到哪一步了？"
        self.assertIsNone(
            self.matcher.match(question, domain="customer", allowed_auth={"public"})
        )
        result = self.matcher.match(
            question, domain="customer", allowed_auth={"public", "USER"}
        )
        self.assertIsNotNone(result)
        self.assertEqual(result.entry["id"], "C-ORD-001")

    def test_below_threshold_is_miss(self) -> None:
        self.assertIsNone(self.matcher.match("asdfghjklqwerty", domain="customer"))

    def test_draft_entry_is_excluded(self) -> None:
        draft = {
            "id": "C-TEST-999",
            "domain": "customer",
            "priority": "P0",
            "question": "跨领域唯一测试问题甲乙丙丁",
            "aliases": ["甲乙丙丁测试"],
            "status": "draft",
        }
        matcher = Matcher([*self.entries, draft])
        self.assertIsNone(matcher.match(draft["question"], domain="customer"))

    def test_normalization(self) -> None:
        self.assertEqual(normalize("怎么付款？，"), normalize("怎么付款"))
        self.assertEqual(normalize("微信支付"), normalize("微信支付"))
        self.assertEqual(phrase_score(normalize("运费怎么算"), normalize("运费怎么算")), 100.0)

    def test_wildcard_pattern_matches_both_word_orders(self) -> None:
        for question in ("手冲咖啡 分类有哪些商品", "分类手冲咖啡 有哪些商品"):
            with self.subTest(question=question):
                result = self.matcher.match(
                    question, domain="customer", allowed_auth={"public", "USER"}
                )
                self.assertIsNotNone(result)
                self.assertEqual(result.entry["id"], "C-SHOP-005")

        # 通配不能反过来把「商品分类列表」的问法抢走。
        result = self.matcher.match(
            "有哪些商品分类", domain="customer", allowed_auth={"public", "USER"}
        )
        self.assertEqual(result.entry["id"], "C-SHOP-004")


if __name__ == "__main__":
    unittest.main()
