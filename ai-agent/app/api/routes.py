"""HTTP 接口。Java 侧只通过这里访问智能层，Python 不碰业务库。"""

from __future__ import annotations

import logging
import time

from fastapi import APIRouter, Depends, File, Header, HTTPException, UploadFile

from ..config import get_settings
from ..emotion.analyzer import analyze as analyze_emotion
from ..graph.build import run_weekly
from ..rag.document_parser import extract_text
from ..rag.indexer import rebuild_all, upsert_article
from ..rag.retriever import retrieve as retrieve_refs
from ..runtime import get_runtime
from ..schemas import (
    EmotionRequest,
    EmotionResponse,
    HealthResponse,
    IndexResult,
    RebuildRequest,
    RetrieveRequest,
    RetrieveResponse,
    UpsertRequest,
    WeeklyRequest,
    WeeklyResponse,
)

logger = logging.getLogger(__name__)
router = APIRouter()


def require_token(x_service_token: str | None = Header(default=None, alias="X-Service-Token")) -> None:
    expected = get_settings().service_token
    if expected and x_service_token != expected:
        raise HTTPException(status_code=401, detail="invalid service token")


@router.get("/health", response_model=HealthResponse)
def health() -> HealthResponse:
    try:
        runtime = get_runtime()
        return HealthResponse(
            status="ok",
            store_backend=getattr(runtime.store, "name", "unknown"),
            embedding_provider=runtime.embedder.name,
            embedding_dim=runtime.embedder.dim,
            indexed_chunks=runtime.store.count(),
        )
    except Exception as exc:  # 配置或依赖有问题时也要能返回，方便 Java 判断降级
        logger.exception("health check failed")
        return HealthResponse(
            status=f"error: {exc}",
            store_backend="unknown",
            embedding_provider=get_settings().resolved_embedding_provider,
            embedding_dim=get_settings().embedding_dim,
            indexed_chunks=0,
        )


@router.post("/v1/document/extract", dependencies=[Depends(require_token)])
async def extract_document(file: UploadFile = File(...)) -> dict:
    """把上传的 PDF / DOCX / TXT / MD 解析成纯文本，交给 Java 落成知识文章。"""
    data = await file.read()
    try:
        title, text = extract_text(file.filename or "document.txt", data)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    logger.info("parsed document=%s chars=%s", file.filename, len(text))
    return {"title": title, "text": text, "chars": len(text)}


@router.post("/v1/retrieve", response_model=RetrieveResponse, dependencies=[Depends(require_token)])
def retrieve(payload: RetrieveRequest) -> RetrieveResponse:
    runtime = get_runtime()
    started = time.perf_counter()
    references, context = retrieve_refs(
        query=payload.query,
        store=runtime.store,
        embedder=runtime.embedder,
        settings=runtime.settings,
        top_k=payload.top_k,
        category_id=payload.category_id,
    )
    elapsed_ms = int((time.perf_counter() - started) * 1000)
    return RetrieveResponse(
        references=references,
        context=context,
        latency_ms=elapsed_ms,
        indexed_chunks=runtime.store.count(),
    )


@router.post("/v1/emotion/analyze", response_model=EmotionResponse, dependencies=[Depends(require_token)])
def emotion(payload: EmotionRequest) -> EmotionResponse:
    """规则优先、LLM 精修；没有 key 时也能返回可用的结构化结果。"""
    return analyze_emotion(payload.text, get_settings())


@router.post("/v1/workflow/weekly", response_model=WeeklyResponse, dependencies=[Depends(require_token)])
def weekly(payload: WeeklyRequest) -> WeeklyResponse:
    """LangGraph 多步工作流：趋势分析 -> 知识检索 -> 生成 -> 风险复核。"""
    result = run_weekly(
        user_id=payload.userId,
        days=payload.days,
        diaries=[diary.model_dump() for diary in payload.diaries],
    )
    report = result.get("report") or {}
    return WeeklyResponse(
        summary=report.get("summary", ""),
        highlights=report.get("highlights", []),
        suggestions=report.get("suggestions", []),
        riskLevel=int(report.get("riskLevel", 0)),
        needsHumanReview=bool(report.get("needsHumanReview", False)),
        generatedBy=report.get("generatedBy", "template"),
        references=report.get("references", []),
        stats=report.get("stats", {}),
        days=int(report.get("days", payload.days)),
        threadId=result.get("thread_id", ""),
    )


@router.post("/v1/index/upsert", response_model=IndexResult, dependencies=[Depends(require_token)])
def upsert(payload: UpsertRequest) -> IndexResult:
    runtime = get_runtime()
    chunks = upsert_article(
        runtime.store, runtime.embedder, payload.article, runtime.settings
    )
    logger.info("indexed article=%s chunks=%s", payload.article.article_id, chunks)
    return IndexResult(
        article_id=payload.article.article_id,
        chunks=chunks,
        total_chunks=runtime.store.count(),
    )


@router.post("/v1/index/rebuild", response_model=IndexResult, dependencies=[Depends(require_token)])
def rebuild(payload: RebuildRequest) -> IndexResult:
    runtime = get_runtime()
    total = rebuild_all(runtime.store, runtime.embedder, payload.articles, runtime.settings)
    logger.info("rebuilt index articles=%s chunks=%s", len(payload.articles), total)
    return IndexResult(chunks=total, total_chunks=runtime.store.count())


@router.delete("/v1/index/{article_id}", response_model=IndexResult, dependencies=[Depends(require_token)])
def delete(article_id: str) -> IndexResult:
    runtime = get_runtime()
    runtime.store.delete(article_id)
    return IndexResult(article_id=article_id, total_chunks=runtime.store.count())
