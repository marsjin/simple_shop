"""基于 question/aliases 的本地意图匹配器（无 LLM、无向量库）。

打分规则：
  1. 精确相等            -> 100
  2. 互为子串            -> 70 + 20 * 短串长度 / 长串长度
  3. 编辑距离相似度      -> SequenceMatcher.ratio() * 65

同分时按 priority（P0 > P1 > P2）排序；低于阈值视为未命中。
匹配前必须按 domain / status / required_auth 过滤，避免跨域同名条目互相抢占。
"""

from __future__ import annotations

import logging
import unicodedata
from dataclasses import dataclass
from difflib import SequenceMatcher

logger = logging.getLogger(__name__)

PRIORITY_RANK = {"P0": 0, "P1": 1, "P2": 2}

# 标点、空白、符号一律不参与匹配；中文、字母、数字保留。
def normalize(text: str, keep_wildcard: bool = False) -> str:
    if not text:
        return ""
    folded = unicodedata.normalize("NFKC", text).lower()
    return "".join(
        ch
        for ch in folded
        if not ch.isspace()
        and ((keep_wildcard and ch == "*") or not unicodedata.category(ch).startswith("P"))
    )


def phrase_score(query: str, phrase: str) -> float:
    """计算单条标准问法/别名的匹配分，query 与 phrase 均已归一化。"""
    if not query or not phrase:
        return 0.0
    if query == phrase:
        return 100.0
    if query in phrase or phrase in query:
        short, long = (query, phrase) if len(query) <= len(phrase) else (phrase, query)
        return 70.0 + 20.0 * len(short) / len(long)
    return 65.0 * SequenceMatcher(None, query, phrase).ratio()


def pattern_score(query: str, pattern: str) -> float:
    """带 * 的通配片段：各段按顺序出现即命中，按字面字符占比给分。"""
    parts = [part for part in pattern.split("*") if part]
    if not parts or not query:
        return 0.0
    pos = 0
    for part in parts:
        idx = query.find(part, pos)
        if idx < 0:
            return 0.0
        pos = idx + len(part)
    literal = sum(len(part) for part in parts)
    return 70.0 + 20.0 * literal / len(query)


@dataclass(frozen=True)
class MatchResult:
    entry: dict
    score: float
    matched_phrase: str
    runner_up_id: str | None = None
    runner_up_score: float = 0.0


class Matcher:
    """按知识条目构建轻量索引。条目变化时直接重建实例即可。"""

    def __init__(self, entries: list[dict], threshold: float = 55.0):
        self.threshold = threshold
        self._index: list[
            tuple[dict, list[tuple[str, str]], list[tuple[str, str]]]
        ] = []
        for entry in entries:
            if entry.get("status") != "published":
                continue
            phrases = [entry["question"], *(entry.get("aliases") or [])]
            patterns = [
                (raw, normalize(raw, keep_wildcard=True))
                for raw in (entry.get("match_patterns") or [])
                if normalize(raw, keep_wildcard=True)
            ]
            self._index.append(
                (
                    entry,
                    [(raw, normalize(raw)) for raw in phrases if normalize(raw)],
                    patterns,
                )
            )

    @property
    def size(self) -> int:
        return len(self._index)

    def match(
        self,
        message: str,
        *,
        domain: str | None = None,
        allowed_auth: set[str] | None = None,
        threshold: float | None = None,
    ) -> MatchResult | None:
        """返回最高分命中条目；allowed_auth=None 表示不做权限过滤。"""
        query = normalize(message)
        if not query:
            return None

        best = None
        second = None
        for entry, phrases, patterns in self._index:
            if domain and entry.get("domain") != domain:
                continue
            if allowed_auth is not None and entry.get("required_auth") not in allowed_auth:
                continue

            top_score = 0.0
            top_phrase = ""
            for raw, normalized in phrases:
                score = phrase_score(query, normalized)
                if score > top_score:
                    top_score, top_phrase = score, raw
            for raw, pattern in patterns:
                score = pattern_score(query, pattern)
                if score > top_score:
                    top_score, top_phrase = score, raw
            if top_score <= 0:
                continue

            key = (top_score, -PRIORITY_RANK.get(entry.get("priority"), 3))
            candidate = (key, entry, top_phrase)
            if best is None or key > best[0]:
                best, second = candidate, best
            elif second is None or key > second[0]:
                second = candidate

        limit = self.threshold if threshold is None else threshold
        if best is None or best[0][0] < limit:
            logger.debug("知识匹配未命中 threshold=%.2f", limit)
            return None

        logger.info(
            "知识匹配命中 id=%s score=%.2f phrase=%s runner_up=%s",
            best[1]["id"], best[0][0], best[2],
            second[1]["id"] if second else None,
        )
        return MatchResult(
            entry=best[1],
            score=best[0][0],
            matched_phrase=best[2],
            runner_up_id=second[1]["id"] if second else None,
            runner_up_score=second[0][0] if second else 0.0,
        )
