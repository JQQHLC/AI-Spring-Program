"""向量存储：优先 Chroma，装不上时退回单文件 JSON（小数据量足够）。"""

from __future__ import annotations

import json
import logging
import math
import threading
from dataclasses import dataclass
from pathlib import Path

from ..config import Settings

logger = logging.getLogger(__name__)


@dataclass
class Hit:
    id: str
    article_id: str
    title: str
    category_id: int
    category_name: str
    chunk_index: int
    content: str
    score: float


def _cosine(a: list[float], b: list[float]) -> float:
    if len(a) != len(b) or not a:
        return 0.0
    dot = sum(x * y for x, y in zip(a, b))
    norm_a = math.sqrt(sum(x * x for x in a))
    norm_b = math.sqrt(sum(y * y for y in b))
    if norm_a == 0 or norm_b == 0:
        return 0.0
    return dot / (norm_a * norm_b)


class ChromaStore:
    name = "chroma"

    def __init__(self, settings: Settings) -> None:
        import chromadb

        self._path = str(settings.data_path / "chroma")
        self._collection_name = settings.chroma_collection
        self._client = chromadb.PersistentClient(path=self._path)
        self._metric = "cosine"
        try:
            self._collection = self._client.get_or_create_collection(
                name=self._collection_name,
                metadata={"hnsw:space": "cosine"},
            )
        except Exception:  # 不同 Chroma 版本的参数兼容
            self._metric = "l2"
            self._collection = self._client.get_or_create_collection(self._collection_name)

    def _score(self, distance: float) -> float:
        if self._metric == "cosine":
            return max(0.0, 1.0 - float(distance))
        # 单位向量的平方 L2 距离：d = 2 - 2cos
        return max(0.0, 1.0 - float(distance) / 2.0)

    def upsert(self, records: list[dict]) -> None:
        if not records:
            return
        self._collection.upsert(
            ids=[record["id"] for record in records],
            embeddings=[record["vector"] for record in records],
            documents=[record["content"] for record in records],
            metadatas=[
                {
                    "article_id": record["article_id"],
                    "title": record["title"],
                    "category_id": int(record.get("category_id") or -1),
                    "category_name": record.get("category_name") or "",
                    "chunk_index": int(record.get("chunk_index") or 0),
                }
                for record in records
            ],
        )

    def delete(self, article_id: str) -> None:
        self._collection.delete(where={"article_id": article_id})

    def clear(self) -> None:
        try:
            self._client.delete_collection(self._collection_name)
        except Exception:
            pass
        try:
            self._collection = self._client.get_or_create_collection(
                name=self._collection_name,
                metadata={"hnsw:space": "cosine"},
            )
            self._metric = "cosine"
        except Exception:
            self._metric = "l2"
            self._collection = self._client.get_or_create_collection(self._collection_name)

    def query(self, vector: list[float], top_k: int, where: dict | None = None) -> list[Hit]:
        total = self._collection.count()
        if total == 0:
            return []
        result = self._collection.query(
            query_embeddings=[vector],
            n_results=min(top_k, total),
            where=where or None,
            include=["documents", "metadatas", "distances"],
        )
        hits: list[Hit] = []
        for chunk_id, document, metadata, distance in zip(
            result["ids"][0],
            result["documents"][0],
            result["metadatas"][0],
            result["distances"][0],
        ):
            metadata = metadata or {}
            hits.append(
                Hit(
                    id=chunk_id,
                    article_id=str(metadata.get("article_id", "")),
                    title=str(metadata.get("title", "")),
                    category_id=int(metadata.get("category_id", -1)),
                    category_name=str(metadata.get("category_name", "")),
                    chunk_index=int(metadata.get("chunk_index", 0)),
                    content=document or "",
                    score=self._score(distance),
                )
            )
        return hits

    def count(self) -> int:
        return int(self._collection.count())

    def indexed_dim(self) -> int | None:
        """Chroma 在写入/查询时自己校验维度，这里不额外探测。"""
        return None

    def indexed_meta(self) -> dict:
        """Chroma 的 collection metadata 另有用途，这里不做模型签名。"""
        return {}


class JsonStore:
    name = "json"

    def __init__(self, settings: Settings) -> None:
        self._file = settings.data_path / "index.json"
        self._lock = threading.Lock()
        self._records: list[dict] = []
        self._meta: dict = {}
        # 由 runtime 注入：每次写入索引时把当前 embedding 模型记进 meta，
        # 以后换了模型能从 index.json 里直接看出旧向量是谁建的。
        self.embedding_signature: dict = {}
        if self._file.exists():
            try:
                payload = json.loads(self._file.read_text(encoding="utf-8"))
                self._records = payload.get("records", [])
                self._meta = payload.get("meta") or {}
            except Exception as exc:  # 文件损坏时重建，不要阻塞启动
                logger.warning("读取索引文件失败，将重建：%s", exc)
                self._records = []
                self._meta = {}

    def _save(self) -> None:
        if self.embedding_signature:
            self._meta = dict(self.embedding_signature)
        tmp = self._file.with_suffix(".json.tmp")
        payload = {"meta": self._meta, "records": self._records}
        tmp.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
        tmp.replace(self._file)

    def upsert(self, records: list[dict]) -> None:
        if not records:
            return
        with self._lock:
            new_ids = {record["id"] for record in records}
            self._records = [record for record in self._records if record["id"] not in new_ids]
            self._records.extend(records)
            self._save()

    def delete(self, article_id: str) -> None:
        with self._lock:
            self._records = [
                record for record in self._records if record.get("article_id") != article_id
            ]
            self._save()

    def clear(self) -> None:
        with self._lock:
            self._records = []
            self._save()

    def query(self, vector: list[float], top_k: int, where: dict | None = None) -> list[Hit]:
        with self._lock:
            candidates = list(self._records)
        category_id = (where or {}).get("category_id")
        hits: list[Hit] = []
        for record in candidates:
            if category_id is not None and int(record.get("category_id") or -1) != int(category_id):
                continue
            hits.append(
                Hit(
                    id=record["id"],
                    article_id=str(record.get("article_id", "")),
                    title=str(record.get("title", "")),
                    category_id=int(record.get("category_id") or -1),
                    category_name=str(record.get("category_name") or ""),
                    chunk_index=int(record.get("chunk_index") or 0),
                    content=str(record.get("content", "")),
                    score=_cosine(vector, record.get("vector", [])),
                )
            )
        hits.sort(key=lambda hit: hit.score, reverse=True)
        return hits[:top_k]

    def count(self) -> int:
        with self._lock:
            return len(self._records)

    def indexed_dim(self) -> int | None:
        """已入库向量的维度，用于换 embedding 模型后提示重建索引。"""
        with self._lock:
            if not self._records:
                return None
            return len(self._records[0].get("vector") or []) or None

    def indexed_meta(self) -> dict:
        """建索引时用的 provider / model / dim，用来判断要不要重建。"""
        with self._lock:
            return dict(self._meta)


class QdrantStore:
    """Qdrant 向量库（直接走 REST，不额外引依赖）。

    和本地 JSON 的区别：它是独立服务，多个 Python 实例共享同一份索引，
    更接近生产形态；启动时校验集合维度，不一致直接报错而不是静默检索空。
    """

    name = "qdrant"

    def __init__(self, settings: Settings) -> None:
        import httpx

        self._client = httpx.Client(base_url=settings.qdrant_url.rstrip("/"), timeout=10)
        self._collection = settings.qdrant_collection
        self._dim = settings.embedding_dim
        self._size = self._dim
        self._ensure_collection()

    def _ensure_collection(self) -> None:
        resp = self._client.get(f"/collections/{self._collection}")
        if resp.status_code == 404:
            create = self._client.put(
                f"/collections/{self._collection}",
                json={"vectors": {"size": self._dim, "distance": "Cosine"}},
            )
            create.raise_for_status()
            return
        resp.raise_for_status()
        vectors = (
            (resp.json().get("result") or {}).get("config", {}).get("params", {}).get("vectors", {})
        )
        size = vectors.get("size") if isinstance(vectors, dict) else None
        if size:
            self._size = int(size)
        if self._size != self._dim:
            raise RuntimeError(
                f"Qdrant 集合 {self._collection} 维度是 {self._size}，"
                f"当前 embedding 维度是 {self._dim}，需要重建索引"
            )

    @staticmethod
    def _point_id(record_id: str) -> str:
        import uuid

        return str(uuid.uuid5(uuid.NAMESPACE_URL, record_id))

    def upsert(self, records: list[dict]) -> None:
        if not records:
            return
        points = [
            {
                "id": self._point_id(record["id"]),
                "vector": record["vector"],
                "payload": {
                    "chunk_id": record["id"],
                    "article_id": str(record["article_id"]),
                    "title": record.get("title") or "",
                    "category_id": int(record.get("category_id") or -1),
                    "category_name": record.get("category_name") or "",
                    "chunk_index": int(record.get("chunk_index") or 0),
                    "content": record.get("content") or "",
                },
            }
            for record in records
        ]
        resp = self._client.put(
            f"/collections/{self._collection}/points",
            params={"wait": "true"},
            json={"points": points},
        )
        resp.raise_for_status()

    def delete(self, article_id: str) -> None:
        resp = self._client.post(
            f"/collections/{self._collection}/points/delete",
            params={"wait": "true"},
            json={
                "filter": {
                    "must": [{"key": "article_id", "match": {"value": str(article_id)}}]
                }
            },
        )
        resp.raise_for_status()

    def clear(self) -> None:
        self._client.delete(f"/collections/{self._collection}")
        self._ensure_collection()

    def query(self, vector: list[float], top_k: int, where: dict | None = None) -> list[Hit]:
        body: dict = {"vector": vector, "limit": top_k, "with_payload": True}
        category_id = (where or {}).get("category_id")
        if category_id is not None:
            body["filter"] = {
                "must": [{"key": "category_id", "match": {"value": int(category_id)}}]
            }
        resp = self._client.post(
            f"/collections/{self._collection}/points/search", json=body
        )
        resp.raise_for_status()
        hits: list[Hit] = []
        for item in resp.json().get("result") or []:
            payload = item.get("payload") or {}
            hits.append(
                Hit(
                    id=str(payload.get("chunk_id") or item.get("id")),
                    article_id=str(payload.get("article_id") or ""),
                    title=str(payload.get("title") or ""),
                    category_id=int(payload.get("category_id", -1)),
                    category_name=str(payload.get("category_name") or ""),
                    chunk_index=int(payload.get("chunk_index") or 0),
                    content=str(payload.get("content") or ""),
                    score=max(0.0, float(item.get("score") or 0.0)),
                )
            )
        return hits

    def count(self) -> int:
        resp = self._client.get(f"/collections/{self._collection}")
        resp.raise_for_status()
        return int((resp.json().get("result") or {}).get("points_count") or 0)

    def indexed_dim(self) -> int | None:
        return self._size

    def indexed_meta(self) -> dict:
        # Qdrant 的集合本身就带维度，模型签名不落在这里（靠维度校验兜底）
        return {}


def build_store(settings: Settings) -> ChromaStore | JsonStore | QdrantStore:
    backend = settings.store_backend.lower()
    if backend == "json":
        return JsonStore(settings)
    if backend == "chroma":
        return ChromaStore(settings)
    if backend == "qdrant":
        return QdrantStore(settings)

    # auto：有 Qdrant 就优先用（它是独立服务，多实例能共享），否则退 Chroma / JSON
    if settings.qdrant_url:
        try:
            return QdrantStore(settings)
        except Exception as exc:
            logger.warning("Qdrant 不可用，尝试 Chroma：%s", exc)
    try:
        return ChromaStore(settings)
    except Exception as exc:
        logger.warning("Chroma 不可用，退回 JSON 存储：%s", exc)
        return JsonStore(settings)
