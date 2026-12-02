"""按 dynamic-bindings.json 取数并渲染 {占位符}。

绑定表里的 derive 是人类可读说明；真正执行的规则在此处按
「绑定键.占位符名」注册，不解析中文字符串，避免规则漂移。
取数失败：有 fallback 用 fallback；无 fallback 触发 handoff，
绝不把带花括号的原始答案或后端错误详情返回给顾客。
"""

from __future__ import annotations

import json
import logging
import re
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Callable

from .backend_client import BackendClient, BackendError

logger = logging.getLogger(__name__)

PLACEHOLDER_RE = re.compile(r"\{([A-Za-z_][A-Za-z0-9_]*)\}")
PATH_PARAM_RE = re.compile(r"\{([A-Za-z_][A-Za-z0-9_]*)\}")
ORDER_NO_RE = re.compile(r"(?<!\d)(\d{12,20})(?!\d)")

# 路径占位符名 → context 键名。{id} 对应商品详情，{orderNo} 对应订单详情。
PATH_PARAM_ALIASES = {
    "orderNo": "orderNo",
    "id": "productId",
    "productId": "productId",
    "categoryId": "categoryId",
}

LOGIN_REQUIRED_REPLY = "登录状态已失效，请重新登录后我再帮您查询。"

STATUS_LABELS = {
    0: "待付款",
    1: "待确认收款",
    2: "待发货",
    3: "已发货",
    4: "已完成",
    5: "已取消",
}
STATUS_HINTS = {
    0: "请在支付超时前完成付款并上传凭证",
    1: "店主正在确认收款，请耐心等待",
    2: "店主会尽快安排发货",
    3: "已发货，可在订单详情查看物流，或确认收货",
    4: "交易已完成，感谢惠顾",
    5: "订单已取消，如需购买请重新下单",
}

HANDOFF_REPLY = "暂时无法获取实时信息，为避免给您错误答复，请联系客服人工核实。"


@dataclass
class RenderResult:
    reply: str
    rendered: bool
    handoff: bool = False
    handoffReason: str | None = None
    used_fallback: list[str] = field(default_factory=list)
    missing: list[str] = field(default_factory=list)
    needLogin: bool = False
    # 取数过程中拿到的事实（如首条分类/商品的名称与 ID），仅用于生成后续快捷问题。
    facts: dict[str, Any] = field(default_factory=dict)


def _rows(data: Any) -> list[dict]:
    if isinstance(data, list):
        return [row for row in data if isinstance(row, dict)]
    if isinstance(data, dict):
        for key in ("list", "items", "skus"):
            if isinstance(data.get(key), list):
                return [row for row in data[key] if isinstance(row, dict)]
    return []


def _money(value: Any) -> str | None:
    try:
        return f"{float(value):.2f}"
    except (TypeError, ValueError):
        return None


def _as_int(value: Any) -> int | None:
    try:
        return int(value)
    except (TypeError, ValueError):
        return None


def _stringify(value: Any) -> str | None:
    if value is None:
        return None
    if isinstance(value, str):
        return value.strip() or None
    if isinstance(value, bool):
        return "是" if value else "否"
    if isinstance(value, (int, float)):
        return str(value)
    # dict / list 不直接进用户文案，必须由 derive 格式化。
    return None


def extract(data: Any, path: str | None) -> Any:
    """支持点路径与 [] 展开，例如 skus[].specText、$ 表示整个响应。"""
    if not path or path == "$":
        return data
    parts = path.split(".")
    current = data
    for index, part in enumerate(parts):
        if part.endswith("[]"):
            base = part[:-2]
            current = current.get(base) if isinstance(current, dict) else None
            if not isinstance(current, list):
                return None
            rest = ".".join(parts[index + 1 :])
            return [extract(item, rest) for item in current] if rest else current
        current = current.get(part) if isinstance(current, dict) else None
        if current is None:
            return None
    return current


# ---- derive 规则表：key = 绑定键.占位符名 ---------------------------------

def _freight_rule(data: Any, _ctx: dict) -> str | None:
    if not isinstance(data, dict):
        return None
    kind = _as_int(data.get("freightType"))
    fixed = _money(data.get("freightFixed"))
    threshold = _money(data.get("freightFreeThreshold"))
    if fixed is None or threshold is None:
        return None
    if kind == 0:
        return "全店包邮"
    if kind == 1:
        return f"固定运费 {fixed} 元"
    if kind == 2:
        return f"满 {threshold} 元包邮，未满收 {fixed} 元"
    return None


def _status_hint(data: Any, _ctx: dict) -> str | None:
    status = _as_int(data.get("status")) if isinstance(data, dict) else None
    return STATUS_HINTS.get(status) if status is not None else None


def _order_items(data: Any, _ctx: dict) -> str | None:
    rows = _rows(data.get("items")) if isinstance(data, dict) else []
    text = "、".join(
        f"{row.get('productName', '商品')} × {row.get('quantity', 1)}"
        for row in rows[:10]
    )
    return text[:200] or None


def _product_specs(data: Any, _ctx: dict) -> str | None:
    rows = _rows(data)
    if not rows:
        return None
    # 单规格商品（specType=0）的 SKU specText 为空串，前端商品详情展示为「默认规格」，
    # 客服沿用同一文案；否则该占位符无值且无 fallback，会把整条答案误判为实时数据不可用。
    specs: list[str] = []
    for row in rows:
        text = _stringify(row.get("specText")) or "默认规格"
        if text not in specs:
            specs.append(text)
    return "、".join(specs[:10]) or None


def _product_stock(data: Any, ctx: dict) -> str | None:
    rows = _rows(data)
    if not rows:
        return None
    selected = ctx.get("specText") or ctx.get("skuSpec")
    if selected:
        for row in rows:
            if str(row.get("specText")) == str(selected):
                return _stringify(row.get("stock"))

    def price_key(row: dict) -> float:
        try:
            return float(row.get("price"))
        except (TypeError, ValueError):
            return float("inf")

    cheapest = min(rows, key=price_key)
    return _stringify(cheapest.get("stock"))


def _product_count(data: Any, _ctx: dict) -> int:
    if isinstance(data, dict) and data.get("total") is not None:
        return data["total"]
    return len(_rows(data))


def _product_items(data: Any, _ctx: dict) -> str | None:
    names = [row.get("name") for row in _rows(data) if row.get("name")]
    return "、".join(str(name) for name in names[:10]) or None


def _address_count(data: Any, _ctx: dict) -> int:
    return len(_rows(data))


def _category_count(data: Any, _ctx: dict) -> int:
    return len(_rows(data))


def _category_items(data: Any, _ctx: dict) -> str | None:
    names = [row.get("name") for row in _rows(data) if row.get("name")]
    return "、".join(str(name) for name in names[:10]) or None


def _order_count(data: Any, _ctx: dict) -> Any:
    if isinstance(data, dict) and data.get("total") is not None:
        return data["total"]
    return len(_rows(data))


def _order_status_count(data: Any, status: int) -> int:
    return sum(1 for row in _rows(data) if _as_int(row.get("status")) == status)


def _order_pending_count(data: Any, _ctx: dict) -> int:
    return _order_status_count(data, 0)


def _order_to_ship_count(data: Any, _ctx: dict) -> int:
    return _order_status_count(data, 2)


def _order_recent(data: Any, _ctx: dict) -> str | None:
    parts = []
    for row in _rows(data)[:5]:
        label = STATUS_LABELS.get(_as_int(row.get("status"))) or "状态未知"
        parts.append(f"{row.get('orderNo', '')}（{label}）")
    return "、".join(parts) or None


def _order_unshipped_items(data: Any, _ctx: dict) -> str | None:
    parts: list[str] = []
    for row in _rows(data):
        status = _as_int(row.get("status"))
        if status not in (0, 2):
            continue
        names = [item.get("productName") for item in _rows(row.get("items")) if item.get("productName")]
        goods = "、".join(str(name) for name in names[:2]) or "商品"
        parts.append(f"{STATUS_LABELS[status]}：{goods}（{row.get('orderNo', '')}）")
        if len(parts) >= 6:
            break
    return "；".join(parts) or None


def _cart_count(data: Any, _ctx: dict) -> Any:
    if isinstance(data, dict) and data.get("count") is not None:
        return data["count"]
    return len(_rows(data))


def _cart_items(data: Any, _ctx: dict) -> str | None:
    parts = []
    for row in _rows(data)[:10]:
        name = row.get("productName") or "商品"
        spec = row.get("specText")
        suffix = f"（{spec}）" if spec else ""
        parts.append(f"{name}{suffix} × {row.get('quantity', 1)}")
    return "、".join(parts) or None


def _masked_phone(data: Any, _ctx: dict) -> str | None:
    phone = data.get("phone") if isinstance(data, dict) else None
    if not isinstance(phone, str) or len(phone) != 11:
        return None
    return phone[:3] + "****" + phone[-4:]


def _admin_stats(data: Any, _ctx: dict) -> str | None:
    if not isinstance(data, dict):
        return None
    parts = [
        f"{label} {data[str(status)]}"
        for status, label in STATUS_LABELS.items()
        if str(status) in data
    ]
    return " / ".join(parts) or None


def _inventory_count(data: Any, _ctx: dict) -> int:
    if isinstance(data, dict) and data.get("total") is not None:
        return data["total"]
    return len(_rows(data))


def _inventory_items(data: Any, _ctx: dict) -> str | None:
    parts = []
    for row in _rows(data)[:10]:
        name = row.get("name") or row.get("productName") or "商品"
        spec = row.get("specText") or row.get("spec")
        suffix = f"（{spec}）" if spec else ""
        parts.append(f"{name}{suffix}：库存 {row.get('stock')} 件")
    return "、".join(parts) or None


DERIVE_FUNCS: dict[str, Callable[[Any, dict], Any]] = {
    "shop.freight_rule.freight_rule": _freight_rule,
    "order.status.hint": _status_hint,
    "order.detail.items": _order_items,
    "product.stock.specs": _product_specs,
    "product.stock.stock": _product_stock,
    "product.list.count": _product_count,
    "product.list.items": _product_items,
    "address.count.count": _address_count,
    "category.list.count": _category_count,
    "category.list.items": _category_items,
    "category.products.count": _product_count,
    "category.products.items": _product_items,
    "order.list.count": _order_count,
    "order.list.recent": _order_recent,
    "order.list.pending": _order_pending_count,
    "order.list.to_ship": _order_to_ship_count,
    "order.list.unshipped_items": _order_unshipped_items,
    "cart.items.count": _cart_count,
    "cart.items.items": _cart_items,
    "user.profile.phone": _masked_phone,
    "admin.order_stats.stats": _admin_stats,
    "admin.inventory_alerts.count": _inventory_count,
    "admin.inventory_alerts.items": _inventory_items,
}


def _first_category(data: Any, _ctx: dict) -> dict[str, Any]:
    rows = _rows(data)
    if not rows:
        return {}
    row = rows[0]
    return {
        key: value
        for key, value in (
            ("firstCategoryName", row.get("name")),
            ("firstCategoryId", row.get("id")),
        )
        if value is not None
    }


def _first_product(data: Any, _ctx: dict) -> dict[str, Any]:
    rows = _rows(data)
    if not rows:
        return {}
    row = rows[0]
    return {
        key: value
        for key, value in (
            ("firstProductName", row.get("name")),
            ("firstProductId", row.get("id")),
        )
        if value is not None
    }


# 绑定键 → 事实提取规则。只记录生成后续快捷问题所需的最小字段。
FACTS_FUNCS: dict[str, Callable[[Any, dict], dict[str, Any]]] = {
    "category.list": _first_category,
    "category.products": _first_product,
}


class Renderer:
    def __init__(self, bindings: dict[str, Any] | str | Path, client: BackendClient):
        if isinstance(bindings, (str, Path)):
            bindings = json.loads(Path(bindings).read_text(encoding="utf-8"))
        self.bindings: dict[str, Any] = bindings["bindings"]
        self.client = client

    @staticmethod
    def prepare_context(message: str, context: dict | None = None) -> dict:
        """订单号优先取前端 context，其次从消息中识别 12–20 位订单号。商品 ID 仅取前端 context。"""
        prepared = dict(context or {})
        if not prepared.get("orderNo"):
            match = ORDER_NO_RE.search(message or "")
            if match:
                prepared["orderNo"] = match.group(1)
        product_id = prepared.get("productId")
        if product_id not in (None, ""):
            try:
                prepared["productId"] = int(product_id)
            except (TypeError, ValueError):
                prepared.pop("productId", None)
        return prepared

    @staticmethod
    def build_path(raw_path: str, ctx: dict) -> str | None:
        """替换路径中的动态占位符；任一占位符缺值时返回 None（不发包）。"""
        names = PATH_PARAM_RE.findall(raw_path)
        if not names:
            return raw_path
        path = raw_path
        for name in names:
            key = PATH_PARAM_ALIASES.get(name)
            if key is None or ctx.get(key) in (None, ""):
                return None
            path = path.replace("{" + name + "}", str(ctx[key]))
        return path

    @staticmethod
    def binding_keys(entry: dict) -> list[str]:
        keys = entry.get("data_binding") or []
        return [keys] if isinstance(keys, str) else list(keys)

    def _resolve(
        self,
        key: str,
        name: str,
        spec: dict,
        data: Any,
        context: dict,
    ) -> Any:
        if "from" in spec:
            return context.get(name)
        if "derive" in spec:
            func = DERIVE_FUNCS.get(f"{key}.{name}")
            return func(data, context) if func and data is not None else None
        raw = extract(data, spec.get("path"))
        if "status_map" in spec:
            return spec["status_map"].get(str(raw))
        return raw

    async def render(
        self,
        entry: dict,
        context: dict | None = None,
        token: str | None = None,
        message: str | None = None,
    ) -> RenderResult:
        ctx = dict(context or {})
        values: dict[str, str] = {}
        facts: dict[str, Any] = {}
        fallback_used: list[str] = []
        missing: list[str] = []
        # 只处理答案真正引用的占位符：一条绑定里未被使用的字段缺失不应触发转人工。
        needed = set(PLACEHOLDER_RE.findall(entry["answer"]))
        logger.info("开始渲染 entry=%s bindings=%s", entry["id"], self.binding_keys(entry))

        for key in self.binding_keys(entry):
            binding = self.bindings.get(key)
            if binding is None:
                missing.append(key)
                continue
            relevant = {
                name: spec
                for name, spec in binding.get("placeholders", {}).items()
                if name in needed
            }
            if not relevant:
                continue

            # 两段式取数：先把用户说的名称解析成 ID，再拿 ID 请求主接口。
            # 解析规则来自绑定表，不解析 derive 里的中文说明。
            lookup = binding.get("lookup")
            if lookup:
                _, lookup_path = lookup["endpoint"].split(" ", 1)
                try:
                    lookup_data = await self.client.get(lookup_path, token=token)
                except BackendError as exc:
                    logger.warning("联查前置取数失败 key=%s path=%s reason=%s",
                                   key, lookup_path, exc)
                    lookup_data = None
                match_field = lookup.get("match_field", "name")
                id_field = lookup.get("id_field", "id")
                param_name = lookup.get("context_param", "id")
                found = None
                for row in _rows(lookup_data):
                    name = row.get(match_field)
                    if isinstance(name, str) and name and name in (message or ""):
                        if found is None or len(name) > len(found[1]):
                            found = (row, name)
                if found:
                    ctx[param_name] = found[0].get(id_field)
                    ctx["category_name"] = found[1]
                    logger.info("联查参数解析 key=%s %s=%s name=%s",
                                key, param_name, ctx[param_name], found[1])
                else:
                    logger.warning("联查名称未识别 key=%s message=%s", key, message)

            endpoint = binding["endpoint"]
            _, raw_path = endpoint.split(" ", 1)
            path = self.build_path(raw_path, ctx)
            data: Any = None
            if path is None:
                # 路径占位符缺值（订单号/商品 ID）时不发请求，避免打到字面量接口。
                logger.warning("路径参数缺失 key=%s endpoint=%s", key, endpoint)
            else:
                try:
                    data = await self.client.get(path, token=token)
                except BackendError as exc:
                    if exc.status in (401, 403):
                        # 登录态失效：不能用 fallback 拼出“0.00 元”这类假数据。
                        logger.warning("登录态失效 key=%s status=%s", key, exc.status)
                        return RenderResult(
                            reply=LOGIN_REQUIRED_REPLY,
                            rendered=False,
                            needLogin=True,
                            handoffReason="登录状态已失效",
                            facts=facts,
                        )
                    logger.warning("动态取数失败 key=%s path=%s status=%s reason=%s",
                                   key, path, exc.status, exc)
                    data = None

            if data is not None:
                fact_func = FACTS_FUNCS.get(key)
                if fact_func:
                    facts.update(fact_func(data, ctx) or {})

            for name, spec in relevant.items():
                value = _stringify(self._resolve(key, name, spec, data, ctx))
                if value is None:
                    if "fallback" in spec:
                        value = _stringify(spec["fallback"])
                        fallback_used.append(name)
                    else:
                        missing.append(name)
                values[name] = value or ""

        if missing:
            logger.warning("渲染字段缺失 entry=%s missing=%s fallback=%s",
                           entry["id"], missing, fallback_used)
            return RenderResult(
                reply=HANDOFF_REPLY,
                rendered=False,
                handoff=True,
                handoffReason="实时数据不可用",
                used_fallback=fallback_used,
                missing=missing,
                facts=facts,
            )

        reply = PLACEHOLDER_RE.sub(
            lambda match: values.get(match.group(1), match.group(0)),
            entry["answer"],
        )
        logger.info("渲染完成 entry=%s fallback=%s", entry["id"], fallback_used)
        return RenderResult(reply=reply, rendered=True, used_fallback=fallback_used, facts=facts)
