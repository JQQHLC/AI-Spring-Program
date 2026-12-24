"""检索：向量召回 -> 阈值过滤 -> 每篇限流 -> 生成引用与上下文。"""

from __future__ import annotations

from ..config import Settings
from ..schemas import Reference
from .html_clean import truncate
from .store import Hit


def _context_block(references: list[Reference]) -> str:
    lines: list[str] = []
    for index, ref in enumerate(references, start=1):
        category = f"（分类：{ref.category_name}）" if ref.category_name else ""
        lines.append(f"【资料{index}】《{ref.title}》{category}\n{ref.content}")
    return "\n\n".join(lines)


def retrieve(
    query: str,
    store,
    embedder,
    settings: Settings,
    top_k: int | None = None,
    category_id: int | None = None,
) -> tuple[list[Reference], str]:
    query = (query or "").strip()
    if not query:
        return [], ""

    limit = top_k or settings.top_k
    vector = embedder.embed([query])[0]
    where = {"category_id": category_id} if category_id is not None else None
    hits: list[Hit] = store.query(vector, top_k=max(limit * 3, limit), where=where)

    selected: list[Reference] = []
    per_article: dict[str, int] = {}
    for hit in hits:
        if hit.score < settings.effective_score_threshold:
            continue
        used = per_article.get(hit.article_id, 0)
        if used >= settings.max_chunks_per_article:
            continue
        per_article[hit.article_id] = used + 1
        selected.append(
            Reference(
                article_id=hit.article_id,
                title=hit.title,
                category_id=hit.category_id if hit.category_id >= 0 else None,
                category_name=hit.category_name or None,
                chunk_index=hit.chunk_index,
                score=round(float(hit.score), 4),
                snippet=truncate(hit.content, 200),
                content=hit.content,
            )
        )
        if len(selected) >= limit:
            break

    return selected, _context_block(selected)
