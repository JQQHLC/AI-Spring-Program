r"""检查 .env 里配的 key / base_url / model 能不能真的调通。

用法（在 ai-agent 目录下）：
    .\.venv\Scripts\python.exe scripts\check_llm.py
"""

from __future__ import annotations

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from app.config import get_settings  # noqa: E402


def mask(key: str) -> str:
    if not key:
        return "(空)"
    if len(key) <= 12:
        return "***"
    return f"{key[:6]}******{key[-4:]}"


def probe(name: str, fn) -> bool:
    try:
        print(f"[OK]   {name}: {fn()}")
        return True
    except Exception as exc:  # 这里就是要看异常，不抛
        text = f"{type(exc).__name__}: {exc}"
        print(f"[FAIL] {name}: {text[:400]}")
        lowered = text.lower()
        if "401" in text or "invalid_api_key" in lowered or "unauthorized" in lowered:
            print("        → key 无效、地域不对，或这不是该平台的 key")
        elif "404" in text or "not found" in lowered or ("model" in lowered and "not" in lowered):
            print("        → base_url 或 model 名不对（base_url 要带 /compatible-mode/v1）")
        elif "connect" in lowered or "timeout" in lowered or "ssl" in lowered or "resolve" in lowered:
            print("        → 网络不通：代理 / 防火墙 / DNS")
        return False


def main() -> int:
    settings = get_settings()
    print("LLM   base_url :", settings.llm_base_url)
    print("LLM   model    :", settings.llm_model)
    print("LLM   key      :", mask(settings.resolved_llm_key))
    print("EMB   base_url :", settings.embedding_base_url)
    print("EMB   model    :", settings.embedding_model)
    print("EMB   key      :", mask(settings.embedding_api_key))
    print("-" * 64)

    from openai import OpenAI

    llm_key = settings.resolved_llm_key
    llm_ok = False
    if not llm_key:
        print("[SKIP] 没有 LLM key，跳过对话检查（情绪/周报会走规则）")
    else:
        client = OpenAI(base_url=settings.llm_base_url, api_key=llm_key, timeout=30)
        llm_ok = probe(
            "chat",
            lambda: client.chat.completions.create(
                model=settings.llm_model,
                messages=[{"role": "user", "content": "只回复两个字：你好"}],
                max_tokens=16,
            ).choices[0].message.content,
        )

    emb_ok = False
    if not settings.embedding_api_key:
        print("[SKIP] 没有 EMBEDDING_API_KEY，RAG 会退回本地 hash（没有语义能力）")
    else:
        client = OpenAI(base_url=settings.embedding_base_url, api_key=settings.embedding_api_key, timeout=30)

        def _embed() -> str:
            response = client.embeddings.create(model=settings.embedding_model, input=["情绪调节方法"])
            dim = len(response.data[0].embedding)
            flag = "一致" if dim == settings.embedding_dim else "不一致，要改 EMBEDDING_DIM 并重建索引"
            return f"维度 {dim}，与配置 {settings.embedding_dim} {flag}"

        emb_ok = probe("embedding", _embed)

    print("-" * 64)
    if not llm_key:
        print("结论：没配 key，只能跑规则路径")
    elif llm_ok and (emb_ok or not settings.embedding_api_key):
        print("结论：配置可用")
    else:
        print("结论：见上面的失败原因")
    return 0 if (llm_ok or not llm_key) else 1


if __name__ == "__main__":
    raise SystemExit(main())
