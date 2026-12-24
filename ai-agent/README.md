# ai-agent：AI 心理健康助手的无状态智能层（SpringAI+LangGraph）

Java 负责业务、权限、会话、SSE；这里只负责 **RAG 索引与检索**（W2 再加结构化分析与 LangGraph 工作流）。
**Python 不连接业务数据库，也不持有用户数据**——数据由 Java 放进请求体。

## 快速启动

```powershell
cd ai-agent
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
Copy-Item .env.example .env    # 填写 EMBEDDING_API_KEY
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

打开 http://127.0.0.1:8000/health 应返回：

```json
{"status":"ok","store_backend":"json","embedding_provider":"openai","embedding_dim":1024,"indexed_chunks":0}
```

> 不想装 Chroma 也能跑：`STORE_BACKEND=auto` 在找不到 Chroma 时会自动退回 `data/index.json`。
> 需要 Chroma 时：`pip install -r requirements-chroma.txt`，然后重建索引。

## 验证脚本

```powershell
# 先验证 .env 里的 key / base_url / model：鉴权、网络、向量维度一次看完
.\.venv\Scripts\python.exe scripts\check_llm.py

# 离线冒烟：hash embedding + JSON 存储，不依赖外网
.\.venv\Scripts\python.exe scripts\smoke_test.py

# Java <-> Python 联调：需要 8000 和 8080 都在跑、数据库有文章，且根目录 .env 已配置 JWT_SECRET
.\.venv\Scripts\python.exe scripts\integration_check.py

# 50 题检索评测：先启动 Java 让索引同步，再跑
.\.venv\Scripts\python.exe eval\build_dataset.py
.\.venv\Scripts\python.exe eval\run_eval.py
```

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/health` | 健康检查（Java 用来判断是否降级） |
| POST | `/v1/retrieve` | 检索，返回 `references` + `context` |
| POST | `/v1/emotion/analyze` | 结构化情绪分析（规则兜底 + LLM 精修） |
| POST | `/v1/document/extract` | 解析上传的 PDF / DOCX / TXT / MD 为纯文本 |
| POST | `/v1/workflow/weekly` | LangGraph 周报：趋势 → 检索 → 生成 → 风险复核 |
| POST | `/v1/index/upsert` | 单篇文章入库（先删旧块再写新块） |
| DELETE | `/v1/index/{article_id}` | 删除某篇文章的全部块 |
| POST | `/v1/index/rebuild` | 全量重建（后台「重建AI索引」按钮调用） |

除 `/health` 外都需要请求头 `X-Service-Token`，值等于 `.env` 里的 `SERVICE_TOKEN`。

## 存储与 Embedding

- `STORE_BACKEND=auto`：优先 Chroma（持久化在 `data/chroma`），未安装时退回 `data/index.json`。
- `EMBEDDING_PROVIDER=auto`：配了 `EMBEDDING_API_KEY` 走千问 `text-embedding-v4`（OpenAI 兼容，1024 维，单次最多 10 条，`EMBEDDING_BATCH_SIZE` 默认已设成 10），否则用本地 hash（**仅用于离线联调，没有语义能力**）。

> 切换 embedding 模型后向量维度会变，必须调用一次「重建索引」，否则 Chroma 会因维度不一致报错；JSON 存储不会报错，但会静默检索不到东西。所以 `index.json` 的 `meta` 里会记录建索引用的模型，启动时模型或维度对不上都会打 WARNING 提示重建。

## 目录

```
app/
  main.py            FastAPI 入口
  config.py          环境变量
  runtime.py         单例装配
  schemas.py         请求/响应模型
  api/routes.py      HTTP 接口
  rag/html_clean.py  富文本转纯文本
  rag/splitter.py    400 字 / 80 重叠切片
  rag/embeddings.py  text-embedding-v4 / hash
  rag/store.py       Chroma / JSON
  rag/indexer.py     入库
  rag/retriever.py   召回 + 阈值 + 引用
scripts/
  smoke_test.py      离线冒烟
  integration_check.py 跨语言联调
```
