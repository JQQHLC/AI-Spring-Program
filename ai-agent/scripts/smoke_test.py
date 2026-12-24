r"""离线冒烟测试：不依赖外网 embedding，也不依赖 Chroma。

用法（在 ai-agent 目录下）：
    .\.venv\Scripts\python.exe scripts\smoke_test.py
"""

import os
import sys
from pathlib import Path

# 让 `python scripts/smoke_test.py` 也能 import 到 app 包
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

os.environ.setdefault("EMBEDDING_PROVIDER", "hash")
os.environ.setdefault("STORE_BACKEND", "json")
os.environ.setdefault("DATA_DIR", "./data/smoke")
os.environ.setdefault("SERVICE_TOKEN", "test-service-token")

from fastapi.testclient import TestClient  # noqa: E402

from app.main import app  # noqa: E402

HEADERS = {"X-Service-Token": os.environ["SERVICE_TOKEN"]}


def main() -> None:
    with TestClient(app) as client:
        health = client.get("/health")
        assert health.status_code == 200, health.text
        print("health:", health.json())

        article = {
            "article": {
                "article_id": "smoke-1",
                "title": "如何识别和管理焦虑情绪",
                "content": (
                    "<h3>识别焦虑</h3><p>心跳加速、出汗、呼吸急促、难以集中注意力。</p>"
                    "<h3>管理方法</h3><p>深呼吸练习、正念冥想、适度运动、必要时寻求专业帮助。</p>"
                ),
                "category_id": 1,
                "category_name": "心理健康基础",
                "tags": "焦虑,情绪管理",
            }
        }
        upsert = client.post("/v1/index/upsert", json=article, headers=HEADERS)
        assert upsert.status_code == 200, upsert.text
        print("upsert:", upsert.json())

        # 未带令牌必须被拒绝
        assert client.post("/v1/retrieve", json={"query": "焦虑"}).status_code == 401

        retrieve = client.post(
            "/v1/retrieve",
            json={"query": "最近总是心跳加速、很焦虑怎么办", "top_k": 4},
            headers=HEADERS,
        )
        assert retrieve.status_code == 200, retrieve.text
        payload = retrieve.json()
        print("retrieve:", payload["references"])
        assert payload["references"], "检索结果为空"
        assert payload["references"][0]["article_id"] == "smoke-1"
        assert "【资料1】" in payload["context"]

        rebuild = client.post(
            "/v1/index/rebuild",
            json={"articles": [article["article"]]},
            headers=HEADERS,
        )
        assert rebuild.status_code == 200, rebuild.text
        print("rebuild:", rebuild.json())

        emotion = client.post(
            "/v1/emotion/analyze",
            json={"text": "我最近总是很焦虑，晚上睡不着"},
            headers=HEADERS,
        )
        assert emotion.status_code == 200, emotion.text
        emotion_body = emotion.json()
        print("emotion:", emotion_body)
        assert emotion_body["primaryEmotion"] == "焦虑", emotion_body
        assert emotion_body["riskLevel"] >= 1, emotion_body
        assert emotion_body["source"] in ("rule", "llm"), emotion_body

        weekly = client.post(
            "/v1/workflow/weekly",
            json={
                "userId": 1,
                "days": 7,
                "diaries": [
                    {"date": "2026-12-01", "moodScore": 4, "dominantEmotion": "焦虑",
                     "triggers": "考试", "content": "最近复习压力很大", "sleepQuality": 2, "stressLevel": 4},
                    {"date": "2026-12-02", "moodScore": 5, "dominantEmotion": "焦虑",
                     "triggers": "失眠", "content": "晚上睡不着", "sleepQuality": 2, "stressLevel": 4},
                ],
            },
            headers=HEADERS,
        )
        assert weekly.status_code == 200, weekly.text
        weekly_body = weekly.json()
        print("weekly:", weekly_body)
        assert weekly_body["generatedBy"] == "template"
        assert weekly_body["summary"]
        assert weekly_body["stats"]["count"] == 2
        assert weekly_body["references"], "周报应带上知识库引用"

        crisis_weekly = client.post(
            "/v1/workflow/weekly",
            json={
                "userId": 1,
                "days": 7,
                "diaries": [
                    {"date": "2026-12-03", "moodScore": 1, "dominantEmotion": "悲伤",
                     "triggers": "绝望", "content": "我真的不想活了", "sleepQuality": 1, "stressLevel": 5},
                ],
            },
            headers=HEADERS,
        )
        assert crisis_weekly.status_code == 200, crisis_weekly.text
        crisis_body = crisis_weekly.json()
        print("crisis weekly:", crisis_body)
        assert crisis_body["riskLevel"] == 3
        assert crisis_body["needsHumanReview"] is True
        assert any("12356" in item for item in crisis_body["suggestions"]), crisis_body

        deleted = client.delete("/v1/index/smoke-1", headers=HEADERS)
        assert deleted.status_code == 200, deleted.text
        print("delete:", deleted.json())

        empty = client.post("/v1/retrieve", json={"query": "焦虑"}, headers=HEADERS)
        assert empty.json()["references"] == [], "删除后不应再检索到内容"
        print("smoke test passed")


if __name__ == "__main__":
    main()
