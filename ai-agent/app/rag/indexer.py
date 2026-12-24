"""文章入库：清洗 -> 切片 -> 向量化 -> 写入向量库。"""

from __future__ import annotations

from ..config import Settings
from ..schemas import ArticleIn
from .html_clean import clean_html
from .splitter import split_text


def build_records(article: ArticleIn, embedder, settings: Settings) -> list[dict]:
    text = clean_html(article.content)
    if not text:
        return []

    chunks = split_text(text, settings.chunk_size, settings.chunk_overlap)
    if not chunks:
        return []

    vectors = embedder.embed(chunks)
    records: list[dict] = []
    for index, (chunk, vector) in enumerate(zip(chunks, vectors)):
        records.append(
            {
                "id": f"{article.article_id}::{index}",
                "article_id": article.article_id,
                "title": article.title,
                "category_id": article.category_id,
                "category_name": article.category_name or "",
                "chunk_index": index,
                "content": chunk,
                "vector": vector,
            }
        )
    return records


def upsert_article(store, embedder, article: ArticleIn, settings: Settings) -> int:
    records = build_records(article, embedder, settings)
    store.delete(article.article_id)
    if records:
        store.upsert(records)
    return len(records)


def rebuild_all(store, embedder, articles: list[ArticleIn], settings: Settings) -> int:
    store.clear()
    total = 0
    for article in articles:
        records = build_records(article, embedder, settings)
        if records:
            store.upsert(records)
            total += len(records)
    return total
