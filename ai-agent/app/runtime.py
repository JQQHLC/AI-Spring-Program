"""运行时单例：把配置、Embedding、向量库组装一次。"""

from __future__ import annotations

import logging
from dataclasses import dataclass
from functools import lru_cache

from .config import Settings, get_settings
from .rag.embeddings import build_embedder
from .rag.store import build_store

logger = logging.getLogger(__name__)


@dataclass
class Runtime:
    settings: Settings
    embedder: object
    store: object


def _signature(embedder) -> dict:
    return {
        "provider": getattr(embedder, "name", ""),
        "model": getattr(embedder, "model_name", ""),
        "dim": embedder.dim,
    }


@lru_cache
def get_runtime() -> Runtime:
    settings = get_settings()
    runtime = Runtime(
        settings=settings,
        embedder=build_embedder(settings),
        store=build_store(settings),
    )

    signature = _signature(runtime.embedder)
    # 之后每次写索引都由 store 把这份签名记进 meta，换模型时能追溯旧向量是谁建的
    setattr(runtime.store, "embedding_signature", signature)

    # 换了 embedding 模型却没重建索引时，旧向量和查询向量不在同一空间，
    # 检索会静默变成「什么都召回不到」，这里提前把原因说清楚。
    indexed_meta = getattr(runtime.store, "indexed_meta", lambda: {})() or {}
    indexed_dim = getattr(runtime.store, "indexed_dim", lambda: None)()
    indexed_model = indexed_meta.get("model")
    records = getattr(runtime.store, "count", lambda: 0)()

    if indexed_dim and indexed_dim != signature["dim"]:
        logger.warning(
            "索引向量维度 %s 与当前 embedding 维度 %s 不一致：请登录后台点「重建AI索引」"
            "（或调用 /v1/index/rebuild）后再用 RAG",
            indexed_dim,
            signature["dim"],
        )
    elif records and indexed_model and indexed_model != signature["model"]:
        logger.warning(
            "索引是用 %s 建的，当前 embedding 是 %s：向量不在同一空间，请重建索引",
            indexed_model,
            signature["model"],
        )
    elif records and not indexed_model and getattr(runtime.store, "name", "") == "json":
        logger.warning(
            "索引里没有 embedding 模型记录（旧版本建的），无法确认与当前 %s 是否一致；"
            "如果换过模型，请登录后台点「重建AI索引」",
            signature["model"],
        )

    return runtime
