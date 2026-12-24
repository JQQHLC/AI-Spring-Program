# AI 心理健康RAG Agent

面向大学生的 AI 心理支持系统：实时对话、情绪日记、知识库、后台运营，以及一个可降级的 Python 智能层。

## 架构（B2：Java 实时 + Python 无状态智能层）

```
Vue3 ──SSE──> Spring Boot（有状态 · 有权限）
                ├─ 实时对话：Spring AI + 记忆 + @Tool + 引用
                ├─ RAG 检索：调 Python，900ms 超时后自动降级
                ├─ 情绪分析：规则即时落库 + Python LLM 异步精修
                ├─ 周报：调 Python LangGraph 工作流
                └─ 危机规则：命中后固定话术 + 12356 转介
                        │ 内部令牌，单向调用
                        ▼
                  FastAPI（无状态 · 不碰业务库）
                   ├─ RAG：HTML 清洗 / 切片 / text-embedding-v4 / Qdrant（可退回 JSON）
                   ├─ 情绪：规则兜底 + LLM 结构化输出
                   └─ LangGraph：趋势 → 检索 → 生成 → 风险复核
```

**边界**：Python 不连数据库、不持有用户数据；`userId` 由 Java 从 JWT 解析后随请求传入。

## 目录

```
ai-vue/             Vue3 + Element Plus 前端
ai-springboot/      Spring Boot 4.1.3 + Spring AI 2.0.3 后端
ai-agent/           FastAPI 智能层（RAG / 情绪 / LangGraph 周报）
docker-compose.yml  一键部署
database/schema.sql 数据库表结构（不含任何用户业务数据）
```

## 本地启动

```powershell
# 0. 环境变量与数据库
Copy-Item .env.example .env    # 必填：MYSQL_ROOT_PASSWORD / JWT_SECRET / AGENT_TOKEN
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS mental_health_assistant CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
mysql -uroot -p mental_health_assistant < database/schema.sql
# SQL 仅包含表结构。首次启动后在页面注册账号；如需管理员，再执行：
# mysql -uroot -p mental_health_assistant -e "UPDATE user SET user_type=2 WHERE username='你的账号'"

# 1. Python 智能层
cd ai-agent
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
Copy-Item .env.example .env    # 填 SERVICE_TOKEN（与根目录 AGENT_TOKEN 一致）及模型 key
uvicorn app.main:app --host 127.0.0.1 --port 8000

# 2. 后端（另一个终端）
cd ai-springboot
mvn spring-boot:run

# 3. 前端
cd ai-vue
npm install
npm run dev
```

先启动 Python，再启动 Java：Java 启动时会把已发布文章同步进索引。顺序反了也能用，登录后台点「重建AI索引」即可。

## Docker

```powershell
Copy-Item .env.example .env    # 必填数据库密码、JWT 密钥、内部令牌；模型 key 不填则走规则模式
docker compose up -d --build
# 前端 http://localhost:8081
# 后端 8080，Python 8000，MySQL 3307（避免和本机 3306 冲突）
```

## 核心能力

| 能力 | 说明 |
|---|---|
| RAG 可溯源 | 回答带 `[1][2]` 引用，点击跳原文；检索失败自动降级为普通回答 |
| 知识库文件上传 | 后台支持 PDF / TXT / MD / DOCX 上传，解析后自动建成文章并切片入库 |
| 情绪花园 | 规则快照即时更新，LLM 异步精修；AI 失败也会更新 |
| 危机兜底 | 规则优先，3 级固定输出 12356 与转介建议，后台可人工复核 |
| 工具化 | `searchKnowledge` / `emotionTrend` / `assessRisk`，userId 服务端注入 |
| 周报 | LangGraph 四步工作流，带 Checkpoint，风险 3 级走独立分支 |
| 评测 | 50 题数据集，Recall@4 / MRR / 延迟 |

## 模型与密钥（默认接千问 / 阿里云百炼）

两侧都走 OpenAI 兼容协议，所以换模型只改环境变量，不动代码：

| 用途 | 默认模型 | 环境变量 |
|---|---|---|
| Java 实时对话（Spring AI） | `qwen-plus` | `LLM_API_KEY` / `LLM_BASE_URL` / `LLM_MODEL` |
| Python 情绪分析、周报 | `qwen-plus` | `LLM_API_KEY` / `LLM_BASE_URL` / `LLM_MODEL` |
| Python RAG Embedding | `text-embedding-v4`（1024 维） | `EMBEDDING_API_KEY` / `EMBEDDING_BASE_URL` / `EMBEDDING_MODEL` |

```powershell
# 只需把 key 写进两份 .env（根目录给 Java / Docker，ai-agent 给 Python）
# 根目录 .env 与 ai-agent\.env
LLM_API_KEY=sk-xxxxxxxx
EMBEDDING_API_KEY=sk-xxxxxxxx
```

Java 侧通过 `spring.config.import` 把根目录 `.env` 当 properties 读进来（Spring Boot 本身不认 `.env`），所以本地 `mvn spring-boot:run` 和 Docker 都不用再手动设环境变量。启动日志会打一行 `AI 对话配置：base-url=... model=... api-key=已配置/未配置`，key 没读到时一眼能看出来。

三个容易踩的坑：

1. **base-url 必须带版本段**：Spring AI 2.0 换成官方 openai-java SDK，只在 `base-url` 后拼 `/chat/completions`，所以千问要写 `https://dashscope.aliyuncs.com/compatible-mode/v1`；旧版的 `completions-path` 在 2.0 已经不生效。
2. **换 embedding 模型必须重建索引**：旧向量和新查询向量不在同一空间，不重建会「检索永远为空」。`index.json` 会记下建索引时用的模型，启动时模型/维度对不上会打 WARNING 提示，后台点「重建AI索引」即可。
3. **`SCORE_THRESHOLD` 要重新标定**：0.35 是按旧模型（bge-m3）调的，换模型后先用 `eval/run_eval.py` 复测 Recall@4。

想换回硅基流动：在 `.env` 里把 `LLM_BASE_URL` / `LLM_MODEL` / `EMBEDDING_BASE_URL` / `EMBEDDING_MODEL` 改成对应的值即可（base-url 记得带 `/v1`），然后重建索引。

## 安全说明

- 仓库不包含 `.env`、真实 API Key、数据库密码、JWT 密钥、内部服务令牌和用户业务数据。
- 敏感配置统一从环境变量 / `.env` 读取；`.env.example` 中只有占位值，部署前必须替换。
- `database/schema.sql` 仅保留表结构，不包含用户、会话、情绪日记、咨询消息等业务数据。

## 已知限制

1. 不配 `LLM_API_KEY` 时 `application.yml` 用占位 key，应用能启动，但对话会返回 401；RAG / 情绪 / 周报的规则路径仍然可用。
2. 向量库默认连本地 Qdrant（QDRANT_URL），连不上时自动退回 JSON 文件，保证离线演示也能跑。
3. Docker 镜像构建需要本机 Docker 守护进程可用。
