"""接口数据结构。"""

from typing import Any

from pydantic import BaseModel, Field


class ArticleIn(BaseModel):
    article_id: str
    title: str
    content: str
    category_id: int | None = None
    category_name: str | None = None
    tags: str | None = None


class UpsertRequest(BaseModel):
    article: ArticleIn


class RebuildRequest(BaseModel):
    articles: list[ArticleIn] = Field(default_factory=list)


class RetrieveRequest(BaseModel):
    query: str
    top_k: int | None = None
    category_id: int | None = None


class Reference(BaseModel):
    article_id: str
    title: str
    category_id: int | None = None
    category_name: str | None = None
    chunk_index: int = 0
    score: float
    snippet: str
    content: str


class RetrieveResponse(BaseModel):
    references: list[Reference]
    context: str
    latency_ms: int
    indexed_chunks: int


class IndexResult(BaseModel):
    article_id: str | None = None
    chunks: int = 0
    total_chunks: int = 0


class HealthResponse(BaseModel):
    status: str
    store_backend: str
    embedding_provider: str
    embedding_dim: int
    indexed_chunks: int
    detail: dict[str, Any] = Field(default_factory=dict)


class EmotionRequest(BaseModel):
    text: str
    history: list[str] = Field(default_factory=list)


class EmotionResponse(BaseModel):
    """字段与 Java 的 EmotionSnapshot、前端情绪花园保持一致（camelCase）。"""

    primaryEmotion: str
    emotionScore: int
    isNegative: bool
    riskLevel: int
    keywords: list[str] = Field(default_factory=list)
    suggestion: str
    icon: str
    label: str
    riskDescription: str
    improvementSuggestions: list[str] = Field(default_factory=list)
    source: str = "rule"


class WeeklyDiary(BaseModel):
    date: str | None = None
    moodScore: int | None = None
    dominantEmotion: str | None = None
    triggers: str | None = None
    content: str | None = None
    sleepQuality: int | None = None
    stressLevel: int | None = None


class WeeklyRequest(BaseModel):
    userId: int
    days: int = 14
    diaries: list[WeeklyDiary] = Field(default_factory=list)


class WeeklyResponse(BaseModel):
    summary: str
    highlights: list[str] = Field(default_factory=list)
    suggestions: list[str] = Field(default_factory=list)
    riskLevel: int = 0
    needsHumanReview: bool = False
    generatedBy: str = "template"
    references: list[dict[str, Any]] = Field(default_factory=list)
    stats: dict[str, Any] = Field(default_factory=dict)
    days: int = 14
    threadId: str = ""
