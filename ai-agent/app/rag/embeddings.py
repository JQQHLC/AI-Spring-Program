"""Embedding 提供方：生产用 OpenAI 兼容接口（千问 text-embedding-v4），离线联调退回本地 hash。"""

from __future__ import annotations

import hashlib
import math
import re
from typing import Iterable, Protocol

from ..config import Settings

_WORD = re.compile(r"[a-z0-9]+")
_CJK = re.compile(r"[\u4e00-\u9fff]")


class Embedder(Protocol):
    name: str
    dim: int

    def embed(self, texts: list[str]) -> list[list[float]]: ...


class HashEmbedder:
    """确定性哈希向量：不依赖网络，只用于本地联调和单元测试。

    它没有语义能力，真实效果必须换成 text-embedding-v4 之类的模型。
    """

    name = "hash"
    model_name = "hash"

    def __init__(self, dim: int = 1024) -> None:
        self.dim = dim

    def _tokens(self, text: str) -> list[str]:
        lowered = text.lower()
        words = _WORD.findall(lowered)
        cjk = _CJK.findall(lowered)
        bigrams = [cjk[i] + cjk[i + 1] for i in range(len(cjk) - 1)]
        return words + cjk + bigrams

    def _one(self, text: str) -> list[float]:
        vector = [0.0] * self.dim
        for token in self._tokens(text):
            digest = hashlib.md5(token.encode("utf-8")).hexdigest()[:8]
            index = int(digest, 16) % self.dim
            vector[index] += 1.0
        norm = math.sqrt(sum(value * value for value in vector))
        if norm > 0:
            vector = [value / norm for value in vector]
        return vector

    def embed(self, texts: list[str]) -> list[list[float]]:
        return [self._one(text) for text in texts]


class OpenAIEmbedder:
    """OpenAI 兼容的 /v1/embeddings，例如百炼的 text-embedding-v4。

    百炼对单次请求条数有限制（v3/v4 都是 10 条），所以批大小要可配置。
    """

    name = "openai"

    def __init__(
        self,
        base_url: str,
        api_key: str,
        model: str,
        dim: int,
        batch_size: int = 10,
    ) -> None:
        from openai import OpenAI

        self._client = OpenAI(base_url=base_url, api_key=api_key)
        self._model = model
        self.model_name = model
        self.dim = dim
        self._batch_size = max(1, batch_size)

    def embed(self, texts: list[str]) -> list[list[float]]:
        vectors: list[list[float]] = []
        for batch in _batched(texts, self._batch_size):
            response = self._client.embeddings.create(model=self._model, input=batch)
            ordered = sorted(response.data, key=lambda item: item.index)
            vectors.extend([list(item.embedding) for item in ordered])
        return vectors


def _batched(items: list[str], size: int) -> Iterable[list[str]]:
    for start in range(0, len(items), size):
        yield items[start : start + size]


def build_embedder(settings: Settings) -> Embedder:
    provider = settings.resolved_embedding_provider
    if provider == "openai":
        if not settings.embedding_api_key:
            raise RuntimeError("EMBEDDING_PROVIDER=openai 但没有配置 EMBEDDING_API_KEY")
        return OpenAIEmbedder(
            base_url=settings.embedding_base_url,
            api_key=settings.embedding_api_key,
            model=settings.embedding_model,
            dim=settings.embedding_dim,
            batch_size=settings.embedding_batch_size,
        )
    return HashEmbedder(dim=settings.embedding_dim)
