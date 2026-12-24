"""服务配置：全部来自环境变量 / .env，避免把密钥写进代码。"""

from functools import lru_cache
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict

BASE_DIR = Path(__file__).resolve().parent.parent


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=str(BASE_DIR / ".env"),
        env_file_encoding="utf-8",
        extra="ignore",
    )

    # 服务鉴权：Java 侧请求必须带 X-Service-Token，必须通过环境变量 / .env 提供
    service_token: str

    # 向量存储：auto / qdrant / chroma / json
    # auto：连得上 Qdrant 就用它，否则退 Chroma，再退本地 JSON
    store_backend: str = "auto"
    data_dir: str = "./data"
    chroma_collection: str = "knowledge_chunks"
    qdrant_url: str = "http://127.0.0.1:6333"
    qdrant_collection: str = "knowledge_chunks"

    # Embedding：auto / openai / hash（默认走千问 text-embedding-v4，OpenAI 兼容接口）
    embedding_provider: str = "auto"
    embedding_base_url: str = "https://dashscope.aliyuncs.com/compatible-mode/v1"
    embedding_api_key: str = ""
    embedding_model: str = "text-embedding-v4"
    embedding_dim: int = 1024
    # 百炼 text-embedding 单次请求最多 10 条，超过会直接报错
    embedding_batch_size: int = 10

    # 情绪分析/周报用的对话模型（OpenAI 兼容）；不配则只用规则
    llm_api_key: str = ""
    llm_base_url: str = "https://dashscope.aliyuncs.com/compatible-mode/v1"
    llm_model: str = "qwen-plus"
    llm_timeout_seconds: int = 20

    # 切片与检索
    chunk_size: int = 400
    chunk_overlap: int = 80
    top_k: int = 4
    score_threshold: float = 0.35
    max_chunks_per_article: int = 2

    @property
    def data_path(self) -> Path:
        path = Path(self.data_dir)
        if not path.is_absolute():
            path = BASE_DIR / path
        path.mkdir(parents=True, exist_ok=True)
        return path

    @property
    def resolved_embedding_provider(self) -> str:
        if self.embedding_provider != "auto":
            return self.embedding_provider
        return "openai" if self.embedding_api_key else "hash"

    @property
    def resolved_llm_key(self) -> str:
        """情绪分析与周报复用同一把 key（千问/百炼），也可以单独配置。"""
        return self.llm_api_key or self.embedding_api_key

    @property
    def effective_score_threshold(self) -> float:
        """hash 向量没有语义能力，分数天然偏低，只用于离线联调。"""
        if self.resolved_embedding_provider == "hash":
            return min(self.score_threshold, 0.05)
        return self.score_threshold


@lru_cache
def get_settings() -> Settings:
    return Settings()
