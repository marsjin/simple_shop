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
import logging
import re
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request

from .access_log import AccessLogMiddleware, mask
from .logging_config import setup_logging

setup_logging()

from .backend_client import BackendClient
from .config import BINDINGS_FILE, HOST, KNOWLEDGE_DIR, MATCH_THRESHOLD, PORT
from .knowledge import KnowledgeStore
from .matcher import MatchResult, Matcher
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
app.add_middleware(AccessLogMiddleware)

logger = logging.getLogger(__name__)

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


_FOLLOWUP_VAR_RE = re.compile(r"\{([A-Za-z_][A-Za-z0-9_]*)\}")
MAX_QUICK_REPLIES = 4


def _quick_replies(
    entry: dict | None,
    facts: dict | None,
    allowed: set[str],
) -> tuple[list[str], list[dict]]:
    """按命中条目生成后续问题；未配置或事实不足时回退固定 P0 列表。

    返回两个等长数组：问题文本与点击时带入的 context。模板占位符只能取
    渲染事实，缺失即跳过该推荐，避免生成点了却答非所问的问题。
    """
    facts = facts or {}
    default = _hot_questions()[:MAX_QUICK_REPLIES]
    if not entry:
        return default, [{} for _ in default]

    by_id = {item["id"]: item for item in store.entries("customer")}
    questions: list[str] = []
    contexts: list[dict] = []
    for item in entry.get("follow_ups") or []:
        if isinstance(item, str):
            ref_id, template, ctx_spec = item, None, {}
        else:
            ref_id = item.get("id")
            template = item.get("template")
            ctx_spec = item.get("context") or {}
        ref = by_id.get(ref_id)
        if not ref or ref_id == entry["id"] or ref.get("status") != "published":
            continue
        if ref.get("required_auth") == "USER" and "USER" not in allowed:
            continue

        unresolved = False

        def fill(match: re.Match) -> str:
            nonlocal unresolved
            value = facts.get(match.group(1))
            if value is None or value == "":
                unresolved = True
                return ""
            return str(value)

        question = _FOLLOWUP_VAR_RE.sub(fill, template or ref["question"])
        if unresolved:
            continue

        ctx_out: dict = {}
        for key, value in ctx_spec.items():
            if isinstance(value, str):
                var = _FOLLOWUP_VAR_RE.fullmatch(value)
                if var:
                    fact_value = facts.get(var.group(1))
                    if fact_value is None or fact_value == "":
                        unresolved = True
                        break
                    value = fact_value
            ctx_out[key] = value
        if unresolved or question in questions:
            continue

        questions.append(question)
        contexts.append(ctx_out)
        if len(questions) >= MAX_QUICK_REPLIES:
            break

    # 事实不足导致有效推荐偏少时用固定列表补足，避免只剩一两个标签。
    for question in default:
        if len(questions) >= MAX_QUICK_REPLIES:
            break
        if question not in questions:
            questions.append(question)
            contexts.append({})

    logger.info("快捷问题生成 entry=%s questions=%s", entry["id"], questions)
    return questions, contexts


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
    entries = store.entries("customer")
    matcher = Matcher(entries, threshold=MATCH_THRESHOLD)
    allowed = _allowed_auth(request)
    matched = matcher.match(payload.message, domain="customer", allowed_auth=allowed)

    # 完整请求参数（脱敏）写入 app.log，与 access.log 的入参互为补充，同 traceId。
    logger.info(
        "咨询入参 message=%s context=%s authenticated=%s matchedId=%s",
        mask(payload.message),
        mask(json.dumps(payload.context.model_dump(), ensure_ascii=False)),
        "USER" in allowed,
        matched.entry["id"] if matched else None,
    )

    def finish(resp: ChatResponse) -> ChatResponse:
        """所有返回分支统一经此处，把完整响应（脱敏）写入 app.log。"""
        logger.info("咨询出参 response=%s", mask(resp.model_dump_json()))
        return resp

    # 未匹配/需登录场景用固定 P0 列表；命中条目后在下方按条目与渲染事实重算。
    quick_replies, quick_reply_contexts = _quick_replies(None, None, allowed)

    bare_order_fallback = False
    if matched is None:
        # 裸订单号兜底：只发订单号没有知识条目里的问法，匹配器打不出分。
        # 复用渲染层的提取规则，保证「消息里的订单号」与渲染取数用同一个值。
        order_no = Renderer.prepare_context(payload.message).get("orderNo")
        order_entry = next(
            (e for e in entries if e.get("id") == "C-ORD-001" and e.get("status") == "published"),
            None,
        ) if order_no else None
        if order_entry:
            if "USER" not in allowed:
                logger.info("咨询需要登录 probe=C-ORD-001 reason=消息含订单号")
                return finish(ChatResponse(
                    reply=LOGIN_HINT,
                    needLogin=True,
                    quickReplies=quick_replies,
                    quickReplyContexts=quick_reply_contexts,
                ))
            # 没有问法可打分，score 保持 null，不伪造匹配分。
            matched = MatchResult(entry=order_entry, score=0.0, matched_phrase="消息中的订单号")
            bare_order_fallback = True
            logger.info("裸订单号兜底命中 id=C-ORD-001")

    if matched is None and allowed == {"public"}:
        # 区分「没这个问题」和「这个问题需要登录」，避免顾客反复换说法。
        probe = matcher.match(payload.message, domain="customer")
        if probe and probe.entry.get("required_auth") == "USER":
            logger.info("咨询需要登录 probe=%s", probe.entry["id"])
            return finish(ChatResponse(
                reply=LOGIN_HINT,
                needLogin=True,
                quickReplies=quick_replies,
                quickReplyContexts=quick_reply_contexts,
            ))

    if matched is None:
        logger.info("未匹配知识条目，转人工")
        return finish(ChatResponse(
            reply=MISS_HINT,
            handoff=True,
            handoffReason="未匹配到相关问题",
            quickReplies=quick_replies,
            quickReplyContexts=quick_reply_contexts,
        ))

    response_score = None if bare_order_fallback else round(matched.score, 2)
    entry = matched.entry
    quick_replies, quick_reply_contexts = _quick_replies(entry, None, allowed)
    handoff_cfg = entry.get("handoff") or {}
    base_handoff = bool(handoff_cfg.get("enabled")) or entry.get("category") == "after_sale"

    if entry.get("answer_type") == "static":
        logger.info("静态答案返回 entry=%s score=%.2f handoff=%s", entry["id"], matched.score, base_handoff)
        return finish(ChatResponse(
            reply=entry["answer"],
            matchedId=entry["id"],
            score=response_score,
            handoff=base_handoff,
            handoffReason=handoff_cfg.get("reason"),
            quickReplies=quick_replies,
            quickReplyContexts=quick_reply_contexts,
            rendered=True,
        ))

    renderer = Renderer(bindings, request.app.state.backend)
    context = renderer.prepare_context(payload.message, payload.context.model_dump())
    keys = renderer.binding_keys(entry)
    if any(key.startswith("order.") for key in keys) and "order.list" not in keys:
        if not context.get("orderNo"):
            logger.info("订单类问题缺少订单号 entry=%s", entry["id"])
            return finish(ChatResponse(
                reply=ORDER_NO_HINT,
                matchedId=entry["id"],
                score=response_score,
                handoff=True,
                handoffReason="缺少订单号",
                quickReplies=quick_replies,
                quickReplyContexts=quick_reply_contexts,
                rendered=False,
            ))
    if any(key == "product.stock" for key in keys) and not context.get("productId"):
        logger.info("库存类问题缺少商品 ID entry=%s", entry["id"])
        return finish(ChatResponse(
            reply=PRODUCT_ID_HINT,
            matchedId=entry["id"],
            score=response_score,
            handoff=True,
            handoffReason="缺少商品 ID",
            quickReplies=quick_replies,
            quickReplyContexts=quick_reply_contexts,
            rendered=False,
        ))

    result = await renderer.render(
        entry,
        context=context,
        token=request.headers.get("authorization"),
        message=payload.message,
    )
    logger.info(
        "动态答案返回 entry=%s rendered=%s handoff=%s needLogin=%s",
        entry["id"], result.rendered, base_handoff or result.handoff, result.needLogin,
    )
    if result.facts:
        quick_replies, quick_reply_contexts = _quick_replies(entry, result.facts, allowed)
    return finish(ChatResponse(
        reply=result.reply,
        matchedId=entry["id"],
        score=response_score,
        handoff=base_handoff or result.handoff,
        handoffReason=handoff_cfg.get("reason") or result.handoffReason,
        quickReplies=quick_replies,
        quickReplyContexts=quick_reply_contexts,
        rendered=result.rendered,
        needLogin=result.needLogin,
    ))


if __name__ == "__main__":
    import uvicorn

    uvicorn.run(app, host=HOST, port=PORT)
