# 本草AI 问答系统

Java 21 + Spring Boot 3.4.8 + AgentScope Java 2.0.5 + **Sa-Token 1.39.0**。
MySQL 保存账号和完整对话，Redis 保存 Sa-Token 登录态、当前用户信息和注册验证码。

项目采用前后端独立构建、独立部署：`frontend/` 使用 React、TypeScript 和 Ant Design X，构建输出为 `frontend/dist/`；Java / Spring Boot 只提供 `/api/**` 接口，不再托管网页，也不包含前端静态资源。前端开发与生产部署见 [前端说明](frontend/README.md)。

## 当前功能

- 邮箱验证码注册、邮箱密码登录、退出登录。
- 用户名仅用于展示，可以重复；邮箱统一去除首尾空格并转为小写，不可重复。
- 个人信息支持上传、更换头像，头像保存到账号，并同步显示在账号菜单和聊天消息中。已有数据库部署前需手动执行 [头像字段迁移](sql/add_user_avatar.sql)。
- 密码使用 Sa-Token 自带的 BCrypt 哈希；密码至少8字符，UTF-8编码后最多72字节。
- Sa-Token 随机64位凭证，通过 `SESSION` Cookie 携带，`HttpOnly`、`SameSite=Strict`。
- 登录信息保存在 Redis Token Session 中，不保存密码哈希；30分钟无操作过期，受保护请求成功鉴权时续期。
- 每次登录生成新凭证；同一浏览器重新登录会废弃旧凭证。允许不同浏览器分别登录，退出仅退出当前凭证。
- 普通用户可创建、查询、重命名、删除自己的对话。完整历史保存在 MySQL，退出或重启后仍保留；模型默认只接收最近10轮上下文。
- 模型成功返回后，在短事务中同时保存问题与回答；失败不保存半条问答。并发请求若基于过期上下文生成回复，保存时返回409，避免错乱。
- 仅在首轮问答成功提交后，使用 Java 21 虚拟线程异步根据首问生成标题；先保留首问截取作为兜底，生成失败不影响回答，也不在后续轮次重新生成。标题保存成功后通过当前用户的 SSE 连接推送，侧栏和当前会话标题同步更新；重连时刷新列表补齐遗漏事件，无需修改表结构。
- 唯一超级管理员由你手动执行独立SQL脚本初始化，可以创建普通管理员；应用启动不创建或修改该账号。
- 已接入 **AgentScope + RAG**：使用阿里云百炼 Embedding，文档分块和向量持久化到独立 PostgreSQL / pgvector；普通和流式问答先由数据库完成相似度 Top-K 召回，再交给 AgentScope 回答。两种管理员均可上传、查看和删除 TXT / Markdown 知识文档。数据库初始化、Embedding 配置及管理接口见 [RAG 模块说明](docs/rag.md)。
- 已接入 **Tavily 联网搜索**：配置密钥后，`web_search` 工具挂载到 AgentScope，并在输入框内提供「联网搜索」入口，可切换「自动 / 强制搜索 / 关闭」三档，由用户控制本轮是否联网；未配置密钥时入口置灰并提示原因，行为不变。配置与说明见 [联网搜索](docs/web-search.md)。
- 图片上传已接入 EasyImages2.0：头像通过「个人信息」上传和更换，通用接口供其他业务复用；配置、启动及接口说明见 [图片上传](docs/image-upload.md)。这与知识文档上传相互独立。
- 回答支持 **结构化引用来源**：知识库召回与联网搜索的结果按编号统一展示为来源卡片（标题、链接、摘要），并随回答保存到 `chat_message.citations`。
- 生成过程支持 **停止生成**（保留已生成的部分内容，不落库）、对最新回答 **重新生成**，以及一键 **复制回答**。
- 历史对话支持 **重命名**：侧栏对话菜单可修改标题，标题最多 40 个字符。

| role | 角色 | 对话及自己的历史 | 管理知识文档 | 创建普通管理员 |
| --- | --- | --- | --- | --- |
| 0 | 普通用户 | 允许 | 禁止 | 禁止 |
| 1 | 超级管理员 | 禁止 | 允许 | 允许 |
| 2 | 普通管理员 | 禁止 | 允许 | 禁止 |

`status`：0正常，1禁用。后端使用 Sa-Token 拦截器统一校验登录，`@SaCheckRole` 检查角色，角色没有继承关系；账号状态与角色在鉴权时按需从数据库读取。

## 本地启动

需要 JDK 21、Maven，以及 MySQL 8.0.16及以上、Redis。项目自带的 Docker Compose 使用 MySQL 8.4 和 Redis 7.4；也可以连接现有服务。

1. 复制配置模板，并编辑实际的数据库、SMTP和模型密钥：

   ```powershell
   Copy-Item .env.example .env
   ```

2. Spring Boot 不会自动加载 `.env`，直接运行 `mvn spring-boot:run` 或 `java -jar` 前，需要在当前 PowerShell 进程显式设置所需环境变量，例如：

   ```powershell
   $env:DB_URL = "jdbc:mysql://127.0.0.1:3306/bishe?useUnicode=true&characterEncoding=UTF-8&connectionTimeZone=UTC"
   $env:DB_USERNAME = "scope"
   $env:DB_PASSWORD = "你的数据库密码"
   mvn spring-boot:run
   ```

   已安装 Docker 时，也可以先用 Compose 启动依赖（MySQL、Redis、pgvector），再按上一步设置环境变量后启动应用：

   ```powershell
   docker compose up -d
   ```

   已有 MySQL 和 Redis 时，先创建应用配置所指向的数据库（字符集 `utf8mb4`），授予应用用户读写权限，再按上一步设置环境变量后启动应用。

3. 应用启动不会检查、创建或迁移数据库表。首次使用空数据库时，在Navicat等MySQL客户端中选中与应用 `DB_URL` 相同的数据库，使用有建表权限的账号手动执行 [sql/init_schema.sql](sql/init_schema.sql)；已有完整业务表时跳过建表脚本。从旧版本升级时，若 `chat_message` 表尚无 `citations` 列，手动执行 [sql/add_message_citations.sql](sql/add_message_citations.sql)（幂等，可重复执行）。需要初始化超级管理员时，再手动执行 [sql/init_super_admin.sql](sql/init_super_admin.sql)。这些脚本均不会随应用启动运行。

4. 另开终端启动前端：

   ```powershell
   cd frontend
   npm.cmd ci
   npm.cmd run dev
   ```

   浏览器访问 <http://127.0.0.1:5173>，前端代理 `/api` 请求到后端 `http://127.0.0.1:8080`。8080 是接口端口，不提供网页。脚本默认的超级管理员邮箱为 `admin@example.com`，密码为 `ScopeAdmin!2026`。可以在执行前修改SQL顶部的用户名、邮箱和BCrypt密码哈希；密码哈希不能直接替换为明文。普通用户在页面通过邮箱验证码注册。

`.env` 已被 Git 忽略，Spring Boot 也不会自动加载它；直接执行 `mvn spring-boot:run` 或 `java -jar` 时，需在启动进程里自行设置所需环境变量。

Docker数据通过命名卷保存，普通停止或重启不会清空账号和历史。默认只将3306和6379映射到本机。

## 配置

| 环境变量 | 默认值 / 用途 |
| --- | --- |
| `DB_URL` | `jdbc:mysql://127.0.0.1:3306/bishe?useUnicode=true&characterEncoding=UTF-8&connectionTimeZone=UTC` |
| `DB_USERNAME` | `scope` |
| `DB_PASSWORD` | 数据库密码，需配置 |
| `MYSQL_ROOT_PASSWORD` | Compose首次初始化MySQL需要，应用不使用root账号 |
| `REDIS_HOST` / `REDIS_PORT` | `127.0.0.1` / `6379` |
| `REDIS_PASSWORD` / `REDIS_DATABASE` | 空 / `0` |
| `MAIL_HOST` / `MAIL_PORT` | `smtp.163.com` / `465`；必须使用发信服务器，不能填POP/IMAP收信服务器 |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | SMTP账号 / 密码或授权码 |
| `MAIL_FROM` | 发件邮箱，默认取 `MAIL_USERNAME` |
| `MAIL_SMTP_AUTH` | 默认 `true` |
| `MAIL_SSL_ENABLED` / `MAIL_STARTTLS` | 默认 `true` / `false`，对应465端口的SSL连接；587端口的STARTTLS连接应设为 `false` / `true` |
| `SESSION_COOKIE_SECURE` | 本地HTTP为 `false`；部署HTTPS时设为 `true` |
| `AGENT_API_KEY` | 模型密钥；也支持 `DASHSCOPE_API_KEY`，不在配置中内置密钥 |
| `AGENT_BASE_URL` / `AGENT_MODEL` | 见 `application.yml`，可替换为任意兼容模型服务 |
| `AGENT_MAX_HISTORY_TURNS` / `AGENT_TIMEOUT` | `10` / `60s` |
| `SERVER_ADDRESS` / `SERVER_PORT` | `127.0.0.1` / `8080` |

建表脚本位于 `sql/init_schema.sql`，仅供手动执行，在空数据库中创建5张业务表：

- `user`：账号、唯一邮箱、密码哈希、数字角色、数字状态。生成列+唯一索引保证最多一位超级管理员；约束禁止禁用超级管理员。
- `chat_conversation`：用户所属的对话、标题、活动时间。
- `chat_message`：消息序号、消息角色、正文及结构化引用来源 JSON（`citations` 列）；对话删除时级联删除消息。
- `rag_document` / `rag_chunk`：RAG 文档元数据与分块正文，详见 [RAG 模块说明](docs/rag.md)。

项目不包含数据库迁移依赖，且已关闭 Spring SQL 自动初始化；启动不会检查迁移历史或执行SQL脚本。业务接口需要数据库中已有相应表结构。
超级管理员初始化脚本位于 `sql/init_super_admin.sql`，与建表脚本分开手动执行。应用不需要超级管理员初始化环境变量，即使尚未执行该SQL也可以正常启动。
脚本具有幂等性：已存在超级管理员时直接跳过，不覆盖账号或密码；数据库唯一索引继续限制最多一位超级管理员。如果脚本配置的邮箱已经属于其他角色，执行会因唯一邮箱约束报错，不会升级已有用户。
公开注册只创建 `role=0`，超级管理员创建接口只创建 `role=2`。接口不接受客户端指定role/status，且未提供超级管理员删除、禁用或改角色接口。

注册验证码保存在Redis，有效期5分钟，同一邮箱60秒内最多发送一次，最多尝试5次；Lua脚本原子校验并消费，成功使用后不能重放。邮箱验证成功后才创建用户，因此没有额外的邮箱验证状态列。
SMTP未配置时，系统仍可供已有账号登录，发送注册验证码返回503；验证码不写日志、不返回给前端。

163邮箱发送注册验证码时，先在邮箱网页版开启SMTP服务，`MAIL_USERNAME`填写完整邮箱地址，`MAIL_PASSWORD`填写客户端授权码。使用 `MAIL_HOST=smtp.163.com`、`MAIL_PORT=465`、`MAIL_SSL_ENABLED=true`、`MAIL_STARTTLS=false`。修改后重启后端；如果通过IDE或直接运行Java启动，需在启动环境中设置这些变量，`.env`不会自动加载。`.env.example`保留通用587端口示例，请按实际服务商成组调整主机、端口和加密方式。

## HTTP接口

所有写接口均依赖同源 Cookie 与登录态，不再额外校验 `X-Requested-With` 请求头。请求体统一使用 JSON。项目不开放跨域；登录后客户端继续携带 `SESSION` Cookie，不通过 URL 或请求体传递登录凭证。

| 方法 | 路径 | 请求 / 用途 |
| --- | --- | --- |
| POST | `/api/auth/email-code` | `{"email":"reader@example.com"}`，发送注册验证码，成功204 |
| POST | `/api/auth/register` | `{"username":"小明","email":"reader@example.com","password":"Password123!","code":"123456"}`，成功201，注册后需登录 |
| POST | `/api/auth/login` | `{"email":"reader@example.com","password":"Password123!"}`，成功200并设置Cookie |
| GET | `/api/auth/me` | 当前用户的id、username、email、role、avatarUrl |
| PUT | `/api/auth/me` | `{"username":"小明","avatarUrl":"http://图床地址/i/图片.png"}`，更新当前用户名字与头像，`avatarUrl` 省略或为 null 表示不改头像，成功200返回完整用户信息 |
| POST | `/api/auth/logout` | 退出当前登录，成功204 |
| POST | `/api/admin/users` | `{"username":"文档管理员","email":"document-admin@example.com","password":"Password123!"}`，仅超管可创建普通管理员 |
| GET | `/api/chat` | 当前模型名、模型与联网搜索配置状态，仅普通用户 |
| GET | `/api/chat/events` | 当前用户的 SSE 推送，`conversation-title` 事件数据为 `{"conversationId":1,"title":"…"}`；25秒心跳，断线自动重连 |
| GET | `/api/chat/conversations` | 当前用户的历史对话列表，按最近活动排序 |
| POST | `/api/chat/conversations` | 无请求体，创建对话，成功201 |
| PATCH | `/api/chat/conversations/{id}` | `{"title":"新标题"}`，重命名自己的对话，成功200 |
| GET | `/api/chat/conversations/{id}` | 查询自己的对话及完整消息，消息含 `citations` |
| POST | `/api/chat/conversations/{id}/messages` | `{"message":"你好","webSearch":"AUTO"}`，返回 `{"reply":"…","citations":[…]}`；`webSearch` 取值 `AUTO`/`ON`/`OFF`，可省略 |
| POST | `/api/chat/conversations/{id}/messages/stream` | `{"message":"你好","webSearch":"AUTO"}`，SSE 流式回答；`delta` 为 `{"delta":"文本片段"}`，保存成功后 `done` 返回 `{"reply":"完整回答","citations":[…]}`，失败时 `error` 返回 `{"status":502,"message":"错误说明"}` |
| POST | `/api/chat/conversations/{id}/regenerate/stream` | `{"webSearch":"AUTO"}`，重新生成最新一条回答；事件格式与流式回答相同 |
| DELETE | `/api/chat/conversations/{id}` | 删除自己的对话，成功204 |

登录示例：

```powershell
$login = @{ email = 'reader@example.com'; password = 'Password123!' } | ConvertTo-Json
Invoke-RestMethod 'http://localhost:8080/api/auth/login' -Method Post `
  -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($login)) `
  -SessionVariable scopeSession
Invoke-RestMethod 'http://localhost:8080/api/chat/conversations' -WebSession $scopeSession
```

错误格式统一为 `{"message":"错误说明"}`。未登录401、权限不足403、对话不存在或属于其他用户404、邮箱重复或并发对话冲突409、验证码发送过频429、模型失败502、配置/数据服务不可用503、模型超时504。

## 构建与验证

前端独立构建（需要 Node.js 22.12 或以上版本）：

```powershell
cd frontend
npm.cmd ci
npm.cmd run build
cd ..
```

前端产物只写入 `frontend/dist/`，由独立 Nginx 等静态服务器部署。仓库提供 `frontend/nginx.conf`：网页由 Nginx 提供，`/api/` 转发到 Java 后端。浏览器通过前端域名访问 API，因此仍使用现有 Cookie 登录方式，无需开放跨域。Vite 的 `API_PROXY_TARGET` 仅影响开发/预览代理；生产代理地址在 Nginx 配置中设置。

后端独立测试和打包，不依赖 Node.js 或前端构建：

```powershell
mvn clean test
mvn package
```

上线分别部署 `frontend/dist/` 和 `target/bencao-ai-0.0.1-SNAPSHOT.jar`。首次从旧版合并部署迁移时运行 `mvn clean package`，清除 `target/classes/static` 旧缓存。前端不再写入或重新生成 `src/main/resources/static/`。详见 [frontend/README.md](frontend/README.md)。

接口集成测试使用H2的MySQL模式执行适配后的生产建表SQL，使用Sa-Token官方内存DAO替代Redis，模型与邮件验证码服务使用测试替身，不调用外部模型或发送邮件。
覆盖空用户表启动不自动创建超级管理员、手动初始化SQL及重复执行、注册角色限制、邮箱登录、Cookie与注销、重新登录更换凭证、角色隔离、唯一超管、对话归属、退出后历史保留、上下文裁剪、失败回滚及旧登录态失效。
真实MySQL、Redis及SMTP仍需在运行环境完成联调。
