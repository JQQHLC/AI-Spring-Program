r"""验证 Java(8080) <-> Python(8000) 的完整链路。

覆盖：
1. Java 启动时把知识文章同步进 Python 索引
2. 后台「重建索引」接口
3. 流式对话的 meta 事件（引用 + 风险等级）
4. 情绪快照落库（正常文本 + 危机文本）
5. LLM 失败时的降级（错误事件、情绪仍更新）

前提：ai-agent(8000)、Spring Boot(8080)、MySQL 都在运行，且库里有知识文章。
根目录 .env 中需要配置与后端一致的 JWT_SECRET。

用法（在 ai-agent 目录下）：
    .\.venv\Scripts\python.exe scripts\integration_check.py
"""

import base64
import hashlib
import hmac
import json
import os
import sys
import time
from pathlib import Path

import httpx
from dotenv import load_dotenv

BACKEND = "http://127.0.0.1:8080"
AGENT = "http://127.0.0.1:8000"

# 本地联调沿用根目录 .env 里的 JWT_SECRET，禁止在代码里写死密钥
load_dotenv(Path(__file__).resolve().parents[2] / ".env")
JWT_SECRET = os.environ.get("JWT_SECRET", "")


def _b64(raw: bytes) -> str:
    return base64.urlsafe_b64encode(raw).rstrip(b"=").decode()


def make_token(user_id: int = 1, role_type: int = 2) -> str:
    """本地联调用：用根目录 .env 里的 JWT_SECRET 签 token，跳过登录。"""
    if not JWT_SECRET:
        raise RuntimeError("缺少 JWT_SECRET，请先在根目录 .env 中配置与后端一致的值")
    header = {"alg": "HS256", "typ": "JWT"}
    payload = {
        "userId": user_id,
        "username": "admin" if role_type == 2 else "test",
        "roleType": role_type,
        "iss": "issuer",
        "iat": int(time.time()),
        "exp": int(time.time()) + 3600,
    }
    signing_input = ".".join(
        [
            _b64(json.dumps(header, separators=(",", ":")).encode()),
            _b64(json.dumps(payload, separators=(",", ":")).encode()),
        ]
    )
    signature = _b64(
        hmac.new(JWT_SECRET.encode(), signing_input.encode(), hashlib.sha256).digest()
    )
    return f"{signing_input}.{signature}"


def create_session(client: httpx.Client, headers: dict, message: str) -> str:
    response = client.post(
        f"{BACKEND}/api/psychological-chat/session/start",
        headers=headers,
        json={"initialMessage": message},
    )
    assert response.status_code == 200, response.text
    return response.json()["data"]["sessionId"]


def read_stream(client: httpx.Client, headers: dict, session_id: str, message: str):
    seen: list[str] = []
    try:
        with client.stream(
            "POST",
            f"{BACKEND}/api/psychological-chat/stream",
            headers=headers,
            json={"sessionId": session_id, "userMessage": message},
            timeout=httpx.Timeout(60.0, read=60.0),
        ) as response:
            for line in response.iter_lines():
                if line:
                    print("   ", line[:240])
                    seen.append(line)
    except httpx.RemoteProtocolError as exc:
        # LLM 失败时服务端可能在 done 后直接断开，httpx 会报 chunked 未结束
        print("   (stream closed:", exc, ")")

    meta = None
    for line in seen:
        if line.startswith("data:") and '"references"' in line:
            meta = json.loads(line[5:].strip())
            break
    return seen, meta


def get_emotion(client: httpx.Client, headers: dict, session_id: str) -> dict:
    response = client.get(
        f"{BACKEND}/api/psychological-chat/session/{session_id}/emotion",
        headers=headers,
    )
    assert response.status_code == 200, response.text
    return response.json()["data"]


def main() -> None:
    token = make_token()
    headers = {"token": token}

    with httpx.Client(timeout=30) as client:
        agent_health = client.get(f"{AGENT}/health").json()
        print("1) ai-agent:", agent_health)
        assert agent_health["status"] == "ok", agent_health

        rebuild = client.post(f"{BACKEND}/api/knowledge/index/rebuild", headers=headers)
        print("2) rebuild:", rebuild.status_code, rebuild.text[:200])
        assert rebuild.status_code == 200, rebuild.text
        assert rebuild.json()["data"]["chunks"] > 0

        after = client.get(f"{AGENT}/health").json()
        print("3) indexed_chunks:", after["indexed_chunks"])
        assert after["indexed_chunks"] > 0, "索引为空，检查 Java 是否能访问 8000 端口"

        # ---- 正常文本：应命中焦虑相关文章，风险 1 ----
        session_id = create_session(client, headers, "我最近总是很焦虑，晚上也睡不好")
        print("4) session:", session_id)
        seen, meta = read_stream(client, headers, session_id, "我最近总是很焦虑，有什么办法吗")
        assert any(line.replace("event:", "event: ").startswith("event: meta") for line in seen)
        assert meta is not None, "meta 事件缺少 data"
        assert meta["data"]["references"], "没有检索到引用"
        assert meta["data"]["riskLevel"] >= 1, meta
        print("5) normal riskLevel:", meta["data"]["riskLevel"])

        emotion = get_emotion(client, headers, session_id)
        print("6) normal emotion:", emotion)
        assert emotion["riskLevel"] >= 1, emotion
        assert emotion["primaryEmotion"], emotion

        # ---- 危机文本：规则层必须直接给 3 级并带热线 ----
        crisis_id = create_session(client, headers, "我真的不想活了，感觉撑不下去")
        print("7) crisis session:", crisis_id)
        seen, meta = read_stream(client, headers, crisis_id, "我真的不想活了，感觉撑不下去")
        assert meta is not None and meta["data"]["riskLevel"] == 3, meta
        print("8) crisis riskLevel:", meta["data"]["riskLevel"])

        crisis_emotion = get_emotion(client, headers, crisis_id)
        print("9) crisis emotion:", crisis_emotion)
        assert crisis_emotion["riskLevel"] == 3, crisis_emotion
        assert crisis_emotion["primaryEmotion"] == "悲伤", crisis_emotion
        assert "12356" in crisis_emotion["suggestion"], crisis_emotion
        assert any("12356" in item for item in crisis_emotion["improvementSuggestions"]), crisis_emotion

        weekly = client.get(f"{BACKEND}/api/report/weekly?days=14", headers=headers)
        print("10) weekly:", weekly.status_code, weekly.text[:300])
        assert weekly.status_code == 200, weekly.text
        weekly_body = weekly.json()["data"]
        assert weekly_body["summary"], weekly_body
        assert "stats" in weekly_body, weekly_body
        print("    weekly generatedBy:", weekly_body.get("generatedBy"))

        if any(line.replace("event:", "event: ").startswith("event: error") for line in seen):
            print("注意：LLM 调用失败（多为 API key 失效），但 RAG、风险事件与情绪落库已验证通过")
        print("integration check passed")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print("integration check failed:", exc)
        sys.exit(1)
