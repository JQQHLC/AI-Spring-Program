"""AI 智能层入口：只做 RAG 索引/检索与后续的智能计算，不直连业务库。"""

from __future__ import annotations

import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI

from .api.routes import router
from .config import get_settings
from .runtime import get_runtime

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)s %(name)s - %(message)s",
)
logger = logging.getLogger("ai-agent")


@asynccontextmanager
async def lifespan(_: FastAPI):
    settings = get_settings()
    logger.info(
        "starting: store=%s provider=%s token=%s",
        settings.store_backend,
        settings.resolved_embedding_provider,
        "set" if settings.service_token else "empty",
    )
    try:
        runtime = get_runtime()
        logger.info(
            "ready: backend=%s embedder=%s chunks=%s",
            runtime.store.name,
            runtime.embedder.name,
            runtime.store.count(),
        )
    except Exception:
        logger.exception("warm-up failed; /health will report the error")
    yield


app = FastAPI(
    title="AI Agent - Knowledge Layer",
    description="心理健康助手的无状态智能层：RAG 索引与检索。",
    version="0.1.0",
    lifespan=lifespan,
)
app.include_router(router)


@app.get("/")
def root() -> dict:
    return {"service": "ai-agent", "docs": "/docs", "health": "/health"}


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("app.main:app", host="0.0.0.0", port=8000, reload=False)
