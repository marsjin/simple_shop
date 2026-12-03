"""运行配置：全部走环境变量，docker-compose 与本地开发共用。"""

from __future__ import annotations

import os
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]

KNOWLEDGE_DIR = Path(
    os.getenv(
        "KNOWLEDGE_DIR", str(REPO_ROOT / "chat-service" / "chatbot" / "knowledge")
    )
)
# 容器内 KNOWLEDGE_DIR=/app/chatbot/knowledge，绑定表路径随之自动对齐。
BINDINGS_FILE = Path(
    os.getenv(
        "BINDINGS_FILE",
        str(KNOWLEDGE_DIR.parent / "bindings" / "dynamic-bindings.json"),
    )
)
BACKEND_URL = os.getenv("BACKEND_URL", "http://backend:8080").rstrip("/")
MATCH_THRESHOLD = float(os.getenv("MATCH_THRESHOLD", "55"))
HOST = os.getenv("HOST", "0.0.0.0")
PORT = int(os.getenv("PORT", "8000"))
