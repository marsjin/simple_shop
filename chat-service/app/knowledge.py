"""知识库加载与 mtime 热重载：改 JSON 不需要重启服务。"""

from __future__ import annotations

import json
import logging
import threading
from pathlib import Path

logger = logging.getLogger(__name__)

KNOWLEDGE_FILES = ("customer.json", "admin.json")


class KnowledgeStore:
    def __init__(self, knowledge_dir: Path):
        self.knowledge_dir = Path(knowledge_dir)
        self._lock = threading.Lock()
        self._cache: dict[str, tuple[int, list[dict]]] = {}

    def _load(self, filename: str) -> list[dict]:
        path = self.knowledge_dir / filename
        mtime = path.stat().st_mtime_ns
        cached = self._cache.get(filename)
        if cached and cached[0] == mtime:
            return cached[1]

        try:
            data = json.loads(path.read_text(encoding="utf-8"))
            entries = data["entries"]
            for entry in entries:
                if entry.get("domain") != data["domain"]:
                    raise ValueError(f"{filename}: {entry['id']} domain 不一致")
        except Exception:
            logger.error("知识库加载失败 file=%s", filename, exc_info=True)
            raise
        self._cache[filename] = (mtime, entries)
        logger.info("知识库加载完成 file=%s entries=%d", filename, len(entries))
        return entries

    def entries(self, domain: str | None = None) -> list[dict]:
        with self._lock:
            merged: list[dict] = []
            for filename in KNOWLEDGE_FILES:
                merged.extend(self._load(filename))
        if domain:
            return [entry for entry in merged if entry["domain"] == domain]
        return merged
