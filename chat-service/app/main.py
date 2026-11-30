"""SimpleShop 智能客服引擎（阶段 2：本地匹配 + 动态取数渲染）。

行为边界：
  - 只加载 domain=customer 的条目，admin 域不对外暴露。
  - required_auth=USER 的条目在未带 Authorization 时不参与匹配，并提示登录。
  - 静态条目直接返回；template/dynamic 条目按绑定表调用现有只读接口渲染。
  - JWT 原样透传，不解析、不存储；身份校验由 Spring Boot 完成。
  - 客服不写业务数据，售后资金类按知识库配置转人工。
"""

from __future__ import annotations

import json
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request

from .backend_client import BackendClient
from .config import BINDINGS_FILE, HOST, KNOWLEDGE_DIR, MATCH_THRESHOLD, PORT
from .knowledge import KnowledgeStore
from .matcher import Matcher
from .models import ChatRequest, ChatResponse, HotItem
from .renderer import Renderer

store = KnowledgeStore(KNOWLEDGE_DIR)
bindings = json.loads(BINDINGS_FILE.read_text(encoding="utf-8"))


@asynccontextmanager
async def lifespan(app: FastAPI):
    app.state.backend = BackendClient()
    try:
        yield
    finally:
        await app.state.backend.aclose()


app = FastAPI(title="SimpleShop Chat Service", version="0.2.0", lifespan=lifespan)

LOGIN_HINT = "登录后即可查询订单相关信息，请先在「我的」页面登录。"
MISS_HINT = "暂时没找到对应的答案，您可以换个说法，或联系客服人工处理。"
ORDER_NO_HINT = "请提供 12–20 位订单号（例如在订单详情页点客服），我就能帮您查询订单进度。"
PRODUCT_ID_HINT = "请从商品详情页点「咨询客服」进入，我就能帮您查询该商品的实时库存与规格。"


def _allowed_auth(request: Request) -> set[str]:
    """阶段 2 仍只按令牌是否存在决定可见条目，验签由后端取数时完成。"""
    return {"public", "USER"} if request.headers.get("authorization") else {"public"}


def _hot_questions() -> list[str]:
    return [
        entry["question"]
        for entry in store.entries("customer")
        if entry.get("priority") == "P0" and entry.get("status") == "published"
    ]


@app.get("/chat-api/health")
def health() -> dict:
    return {"status": "ok", "entries": len(store.entries())}


@app.get("/chat-api/hot")
def hot() -> dict:
    items: list[HotItem] = [
        HotItem(id=entry["id"], question=entry["question"])
        for entry in store.entries("customer")
        if entry.get("priority") == "P0" and entry.get("status") == "published"
    ]
    return {"items": [item.model_dump() for item in items]}


@app.post("/chat-api/message")
async def message(payload: ChatRequest, request: Request) -> ChatResponse:
    matcher = Matcher(store.entries("customer"), threshold=MATCH_THRESHOLD)
    allowed = _allowed_auth(request)
    matched = matcher.match(payload.message, domain="customer", allowed_auth=allowed)

    if matched is None and allowed == {"public"}:
        # 区分「没这个问题」和「这个问题需要登录」，避免顾客反复换说法。
        probe = matcher.match(payload.message, domain="customer")
        if probe and probe.entry.get("required_auth") == "USER":
            return ChatResponse(
                reply=LOGIN_HINT,
                needLogin=True,
                quickReplies=_hot_questions(),
            )

    if matched is None:
        return ChatResponse(
            reply=MISS_HINT,
            handoff=True,
            handoffReason="未匹配到相关问题",
            quickReplies=_hot_questions(),
        )

    entry = matched.entry
    handoff_cfg = entry.get("handoff") or {}
    base_handoff = bool(handoff_cfg.get("enabled")) or entry.get("category") == "after_sale"

    if entry.get("answer_type") == "static":
        return ChatResponse(
            reply=entry["answer"],
            matchedId=entry["id"],
            score=round(matched.score, 2),
            handoff=base_handoff,
            handoffReason=handoff_cfg.get("reason"),
            quickReplies=_hot_questions(),
            rendered=True,
        )

    renderer = Renderer(bindings, request.app.state.backend)
    context = renderer.prepare_context(payload.message, payload.context.model_dump())
    keys = renderer.binding_keys(entry)
    if any(key.startswith("order.") for key in keys) and "order.list" not in keys:
        if not context.get("orderNo"):
            return ChatResponse(
                reply=ORDER_NO_HINT,
                matchedId=entry["id"],
                score=round(matched.score, 2),
                handoff=True,
                handoffReason="缺少订单号",
                quickReplies=_hot_questions(),
                rendered=False,
            )
    if any(key == "product.stock" for key in keys) and not context.get("productId"):
        return ChatResponse(
            reply=PRODUCT_ID_HINT,
            matchedId=entry["id"],
            score=round(matched.score, 2),
            handoff=True,
            handoffReason="缺少商品 ID",
            quickReplies=_hot_questions(),
            rendered=False,
        )

    result = await renderer.render(
        entry,
        context=context,
        token=request.headers.get("authorization"),
    )
    return ChatResponse(
        reply=result.reply,
        matchedId=entry["id"],
        score=round(matched.score, 2),
        handoff=base_handoff or result.handoff,
        handoffReason=handoff_cfg.get("reason") or result.handoffReason,
        quickReplies=_hot_questions(),
        rendered=result.rendered,
        needLogin=result.needLogin,
    )


if __name__ == "__main__":
    import uvicorn

    uvicorn.run(app, host=HOST, port=PORT)
