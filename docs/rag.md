# AgentScope + pgvector + 阿里云百炼 Embedding

问答链路：用户最新问题 → 阿里云百炼 Embedding → PostgreSQL / pgvector 余弦相似度 Top-K 召回 → 根据 document_id/chunk_number 回 MySQL 读取正文和来源 → 带来源编号的参考上下文 → AgentScope ReActAgent → 回答。账号、聊天记录以及 RAG 文档元数据和分块正文全部存放在 MySQL；PostgreSQL 仅保存向量及其键。

普通回答和 SSE 流式回答都必须先完成检索。历史对话仍由原有数据库加载；检索资料只加入本轮 Agent 的系统上下文，不写入历史消息。异步标题生成不使用 RAG。

## 启用

在服务启动环境中设置以下配置（`.env.example` 有完整示例；若使用 IDE 启动，需自行注入环境变量）：

```dotenv
RAG_ENABLED=true
RAG_DB_URL=jdbc:postgresql://127.0.0.1:5432/scope_rag
RAG_DB_USERNAME=scope_rag
RAG_DB_PASSWORD=你的PostgreSQL密码
RAG_EMBEDDING_API_KEY=你的阿里云百炼API密钥
RAG_EMBEDDING_BASE_URL=https://dashscope.aliyuncs.com/compatible-mode/v1
RAG_EMBEDDING_MODEL=text-embedding-v3
RAG_EMBEDDING_DIMENSIONS=1024
```

Embedding 使用阿里云百炼的 OpenAI-compatible `/embeddings` 接口，和聊天模型独立配置。默认请求 `text-embedding-v3` 的 1024 维输出，并显式传递 `dimensions` 参数。请使用与配置端点同地域、已开通对应模型权限的百炼 API Key。`AGENT_API_KEY` 仍然只用于回答模型，不能替代 `RAG_EMBEDDING_API_KEY`。

`compose.yaml` 已提供 `pgvector/pgvector:pg17` 服务。先设置密码并启动 PostgreSQL：

```powershell
docker compose --env-file .env up -d pgvector
```

先在 MySQL 业务库执行 [sql/init_schema.sql](../sql/init_schema.sql)（其中包含 `rag_document` 和 `rag_chunk`），再在 PostgreSQL 数据库 `scope_rag` 中执行 [sql/init_rag_pgvector.sql](../sql/init_rag_pgvector.sql)，创建 `vector` 扩展和只保存向量的 `rag_embedding` 表。可通过 Navicat 等客户端执行；扩展安装可能需要管理员权限。应用不会自动建库、建表或执行迁移，也不会改动现有 MySQL 表。

也可以执行以下 PowerShell 命令（请将 `scope_rag` 替换为实际数据库用户名）：

```powershell
Get-Content -Raw -Encoding UTF8 sql/init_rag_pgvector.sql | docker compose exec -T pgvector psql -v ON_ERROR_STOP=1 -U scope_rag -d scope_rag
```

初始化脚本将向量列固定为 `vector(1024)`，同时约束文档的维度元数据。使用其他维度时，需在首次建表前同步调整 SQL 中两处 `1024`、`RAG_EMBEDDING_DIMENSIONS` 和百炼支持的输出维度；已有数据必须重新向量化，单纯重新执行 `CREATE TABLE IF NOT EXISTS` 不会迁移表结构。应用支持 1–2000 维配置，但实际模型及数据库列必须同时支持所配置的维度。

重启后以超级管理员或普通管理员登录，在工作台的「知识库文档」上传 UTF-8 编码 `.txt` 或 `.md` 文档。单文件最多 10 MB、256 个分块。上传会等待向量化和保存成功，之后所有普通用户的新提问即可检索该共享知识库。删除文档后，后续新检索不再使用其内容；已经开始的回答仍可使用召回快照，已有聊天历史也不会被修改。

当前不支持 PDF、Word、网页解析，也不进行文档权限细分。同名上传会创建独立文档；更新内容时应先上传新版，再删除旧版。

## 配置

| 环境变量 | 默认值 | 含义 |
| --- | --- | --- |
| `RAG_ENABLED` | `true` | 关闭时直接使用原有 Agent 问答，管理写操作返回 503 |
| `RAG_DB_URL` | `jdbc:postgresql://127.0.0.1:5432/scope_rag` | 独立 RAG PostgreSQL JDBC 地址 |
| `RAG_DB_USERNAME` | `scope_rag` | PostgreSQL 用户名 |
| `RAG_DB_PASSWORD` | 空 | PostgreSQL 密码，必须配置 |
| `RAG_EMBEDDING_API_KEY` | 空 | 独立的阿里云百炼模型密钥 |
| `RAG_EMBEDDING_BASE_URL` | 上述 DashScope 地址 | 不含 `/embeddings` 的 API 根地址 |
| `RAG_EMBEDDING_MODEL` | `text-embedding-v3` | 向量模型名称 |
| `RAG_EMBEDDING_DIMENSIONS` | `1024` | 请求输出维度，须与 PostgreSQL 向量列一致 |
| `RAG_TIMEOUT` | `30s` | 每批 Embedding 请求超时；每批最多 16 个文本 |
| `RAG_CHUNK_SIZE` | `800` | 分块字符数（UTF-16 单元） |
| `RAG_CHUNK_OVERLAP` | `120` | 相邻分块重叠字符数 |
| `RAG_TOP_K` | `5` | 最多召回片段数 |
| `RAG_MIN_SCORE` | `0.35` | 最低余弦相似度，需按知识库和模型调优 |
| `RAG_MAX_CONTEXT_CHARS` | `6000` | 本轮参考资料总字符预算，含来源信息 |

当前 Embedding 配置下的知识库为空或没有相关片段时，允许模型继续回答，并提示资料不足；Embedding 或 PostgreSQL 请求失败时返回错误，不静默跳过检索。提示词要求模型用 `[编号]` 和文件名标注参考来源；引用是生成式行为，不保证模型始终遵守。普通用户的问题会发送到所配置的百炼向量模型服务。

文档元数据和分块正文在上传时写入 MySQL，分块向量写入 PostgreSQL，不再保存为本地 JSON，也不在 Java 内存扫描向量。召回使用 pgvector 的 `<=>` 余弦距离操作符，数据库内按距离排序、限制 Top-K 并按分数阈值过滤。默认使用精确检索；初始化 SQL 另附可选 HNSW 索引语句，启用近似索引后需评估带模型过滤条件时的召回率。文档按 Embedding 模型、端点地址和维度隔离检索，管理列表则显示全部文档。切换模型或地址后需重新导入文档；旧文档保留但不会被新配置检索。

Compose 将 PostgreSQL 数据保存在 `pgvector-data` 命名卷中；生产部署应备份数据库。多个应用实例可以连接同一个 PostgreSQL 数据库。旧版 `data/rag/*.json` 不自动迁移或删除，请保留备份并通过管理页面重新上传源 TXT / Markdown 文档。`RAG_DIRECTORY` 已不再使用。

## 管理接口

所有接口需要登录，且角色必须为超级管理员 `1` 或普通管理员 `2`，沿用 `SESSION` Cookie。

| 方法 | 路径 | 行为 |
| --- | --- | --- |
| GET | `/api/admin/knowledge/documents` | 返回 `[{"id":"UUID","name":"guide.md","chunks":3}]` |
| GET | `/api/admin/knowledge/documents/{id}/chunks` | 返回该文档的分片列表 `[{"number":1,"text":"..."}]`，按分片编号升序 |
| POST | `/api/admin/knowledge/documents` | multipart 的 `file` 字段上传，成功 201 |
| DELETE | `/api/admin/knowledge/documents/{id}` | 删除文档及向量，成功 204 |

Embedding 网络调用在事务之外完成。上传先写入 MySQL 文档和正文，再写入 PostgreSQL 向量；向量写入失败会补偿删除 MySQL 文档。删除时分别删除向量和 MySQL 文档，MySQL 外键级联删除全部分块正文。

## 验证

```powershell
mvn test
cd frontend
npm.cmd run build
```

默认自动测试使用 H2 验证关系持久化、事务回滚和级联删除，使用模拟对象验证 pgvector 查询参数，使用本地 HTTP 服务验证 Embedding 与 AgentScope 调用链。H2 不模拟 pgvector 距离计算。

真实 pgvector 集成测试需准备一个专用测试数据库（用户需具备创建 schema、建表及安装扩展权限），然后运行：

```powershell
$env:RAG_TEST_DB_URL = 'jdbc:postgresql://127.0.0.1:5432/scope_rag_test'
$env:RAG_TEST_DB_USERNAME = 'scope_rag'
$env:RAG_TEST_DB_PASSWORD = '测试库密码'
mvn test '-Dtest=PgVectorDatabaseTest'
```

该测试创建并清理独立临时 schema，验证真实距离排序、阈值过滤、模型隔离、重新创建存储对象后的读取及级联删除；未设置 `RAG_TEST_DB_URL` 时明确跳过。部署后仍需使用有效百炼和聊天模型密钥完成一次真实导入与问答联调。

