"""客服引擎的请求/响应模型。字段为阶段 2/3 预留，前端可提前按此结构对接。"""

from __future__ import annotations

from typing import Any

from pydantic import BaseModel, Field


class ChatContext(BaseModel):
    orderNo: str | None = None
    productId: int | None = None


class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=500)
    context: ChatContext = Field(default_factory=ChatContext)


class ChatResponse(BaseModel):
    reply: str
    matchedId: str | None = None
    score: float | None = None
    handoff: bool = False
    handoffReason: str | None = None
    quickReplies: list[str] = Field(default_factory=list)
    # 与 quickReplies 一一对应：点击推荐问题时一并带入的 context（如商品 ID）。
    quickReplyContexts: list[dict[str, Any]] = Field(default_factory=list)
    needLogin: bool = False
    # 阶段 1 的 template 条目尚未取数，rendered=false；阶段 2 接入后恒为 true。
    rendered: bool = True


class HotItem(BaseModel):
    id: str
    question: str
