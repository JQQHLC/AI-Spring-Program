r"""RAG 检索评测：Recall@K + MRR + 平均延迟。

前提：ai-agent 已启动，且索引里有文章（Java 启动时会自动同步，或后台点「重建AI索引」）。

用法：
    .\.venv\Scripts\python.exe eval\run_eval.py
    .\.venv\Scripts\python.exe eval\run_eval.py --top-k 4 --base-url http://127.0.0.1:8000
"""

from __future__ import annotations

import argparse
import json
import os
import statistics
import time
from pathlib import Path

import httpx
from dotenv import load_dotenv

BASE_DIR = Path(__file__).resolve().parent.parent
load_dotenv(BASE_DIR / ".env")
DEFAULT_TOKEN = os.environ.get("SERVICE_TOKEN", "")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", default="http://127.0.0.1:8000")
    parser.add_argument("--token", default=DEFAULT_TOKEN)
    parser.add_argument("--top-k", type=int, default=4)
    parser.add_argument("--dataset", default=str(Path(__file__).parent / "dataset.jsonl"))
    parser.add_argument("--out", default=str(Path(__file__).parent / "report.json"))
    args = parser.parse_args()
    if not args.token:
        parser.error("缺少服务令牌：请设置 ai-agent/.env 中的 SERVICE_TOKEN，或传入 --token")

    rows = [
        json.loads(line)
        for line in Path(args.dataset).read_text(encoding="utf-8").splitlines()
        if line.strip()
    ]

    headers = {"X-Service-Token": args.token}
    hits = 0
    reciprocal_rank = 0.0
    latencies: list[float] = []
    details: list[dict] = []

    with httpx.Client(timeout=30) as client:
        health = client.get(f"{args.base_url}/health").json()
        if not health.get("indexed_chunks"):
            print("警告：索引为空，先启动 Java 触发同步，或在后台点「重建AI索引」")
            return

        for row in rows:
            started = time.perf_counter()
            response = client.post(
                f"{args.base_url}/v1/retrieve",
                json={"query": row["question"], "top_k": args.top_k},
                headers=headers,
            )
            response.raise_for_status()
            latency = (time.perf_counter() - started) * 1000
            latencies.append(latency)

            references = response.json().get("references", [])
            ids = [ref["article_id"] for ref in references]
            rank = ids.index(row["expected"]) + 1 if row["expected"] in ids else None
            if rank:
                hits += 1
                reciprocal_rank += 1 / rank

            details.append(
                {
                    "id": row["id"],
                    "question": row["question"],
                    "expected": row["expected"],
                    "returned": ids,
                    "rank": rank,
                    "latency_ms": round(latency, 1),
                }
            )

    total = len(rows)
    recall = hits / total if total else 0
    mrr = reciprocal_rank / total if total else 0
    report = {
        "total": total,
        "top_k": args.top_k,
        "recall_at_k": round(recall, 4),
        "mrr": round(mrr, 4),
        "hit_at_1": round(sum(1 for item in details if item["rank"] == 1) / total, 4),
        "latency_p50_ms": round(statistics.median(latencies), 1),
        "latency_p95_ms": round(
            sorted(latencies)[max(0, int(len(latencies) * 0.95) - 1)], 1
        ),
        "details": details,
    }
    Path(args.out).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

    print(f"题目数: {total}")
    print(f"Recall@{args.top_k}: {report['recall_at_k'] * 100:.1f}%")
    print(f"MRR: {report['mrr']:.3f}    Hit@1: {report['hit_at_1'] * 100:.1f}%")
    print(f"延迟 P50/P95: {report['latency_p50_ms']}ms / {report['latency_p95_ms']}ms")
    print(f"未命中题目: {[item['id'] for item in details if item['rank'] is None]}")
    print(f"详细报告: {args.out}")


if __name__ == "__main__":
    main()
