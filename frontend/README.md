# 本草AI 前端

React + TypeScript + Vite，使用 Ant Design X 的 Conversations、Bubble.List、Sender 和 Welcome，以及 Ant Design 登录表单和管理表单。AI 回复由 XMarkdown 渲染，支持标题、强调、列表、引用、代码块和 GFM 表格；用户输入按纯文本显示。

## 开发

安装 Node.js 22.12 或以上版本。在项目根目录启动 Java 后端（参见根目录 README），另开终端：

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

访问 http://127.0.0.1:5173。Vite 将 `/api` 代理至 `http://127.0.0.1:8080`。后端地址改变时，将 `.env.example` 复制为 `.env.local`，修改 `API_PROXY_TARGET` 后重启 Vite。该变量只在 Vite 进程中使用，不进入浏览器包。前端使用同源 Cookie，写请求不再额外携带 `X-Requested-With` 请求头。

## 构建与部署

```powershell
cd frontend
npm.cmd run build
```

构建前先进行 TypeScript 检查，结果只写入 `frontend/dist/`，每次构建自动清理旧产物。SVG 从 `public/` 复制。Java 后端不包含网页，`src/main/resources/static/` 及旧版脚本已删除，前后端构建互不依赖。

本地检查构建产物可运行 `npm.cmd run preview`，访问 http://127.0.0.1:4173；预览同样代理 `/api` 到后端。Vite preview 用于本地验收，生产环境使用 Nginx 等静态服务器。

生产部署示例：

1. 单独构建后端 JAR 并启动，默认监听 `127.0.0.1:8080`，数据库、Redis、邮件和模型配置仍只属于后端。
2. 将 `dist/` 内的文件复制至独立 Nginx 安装目录的 `html/`。仓库中的 `nginx.conf` 是完整示例，可作为该实例的 `conf/nginx.conf`；已有站点时将对应 server 配置合并到现有配置中。
3. 检查 `proxy_pass` 指向实际后端地址，执行 `nginx -t` 检查后启动或重载 Nginx，浏览器访问 Nginx 站点。示例以 Nginx 与后端在同一台机器为默认；跨主机/容器时需修改地址，并让后端监听可达的内部网络地址。
4. 生产使用 HTTPS 时配置站点证书，并设置后端 `SESSION_COOKIE_SECURE=true`。

请求关系：浏览器 → 独立前端 Nginx；其中 `/api/**` → Java 后端。这是前后端独立部署，通过反向代理保留浏览器同源访问，不需要把登录改成跨域 Cookie，也不需要放开 CORS。Nginx 保留 `/api` 路径、Cookie、自定义请求头和错误状态，接口请求不会落到 SPA 首页。不要在代理中自动添加 `X-Requested-With`；后端已不再校验该请求头。

`API_PROXY_TARGET` 只影响 Vite dev/preview；修改生产接口地址应调整 Nginx 的 `proxy_pass`。Maven 不执行 npm，npm 构建也不操作 Java 资源目录。

## 行为与边界

- 保留品牌 SVG、用户人像 SVG、AI 机器人 SVG；窄屏会话列表使用抽屉。
- 邮箱验证码注册、登录、注销；普通用户会话创建、切换、删除和历史加载。
- 超级管理员保留创建普通管理员入口；两种管理员均可在「知识库文档」上传、查看和删除 TXT / Markdown 文档，向量化后用于 AgentScope 问答前的 RAG 召回。配置与部署说明见 [RAG 模块](../docs/rag.md)。
- 后端以 SSE 逐字返回回答，前端边接收边流式渲染：`src/api.ts` 的 `streamReply` 解析 `delta` / `done` / `error` 事件，`App` 在 `delta` 到达时增量更新消息；等待首个片段期间显示等待状态。
- Markdown 禁止执行原始 HTML，限制链接和图片协议，宽表格与代码块局部滚动。
- 模型失败时恢复问题输入，不将未成功的问答显示为已保存。
- 输入框右下角提供「联网搜索」入口，点开可在自动 / 强制搜索 / 关闭三档间切换；后端未配置 Tavily Key 时入口置灰并给出提示，刷新后恢复默认「自动」。
- 助手回答下方提供「复制回答」与「重新生成」按钮，生成期间可「停止」；停止通过 AbortController 中断 SSE 流，保留已显示的部分内容。
- 助手回答支持结构化引用来源：知识库引用与联网引用统一编号，以卡片形式展示，随历史消息持久化。
- 侧栏会话支持「重命名对话」，标题最长 40 字。
- 数据库、Redis、SMTP 和模型密钥仍按根目录 README 配置，不进入前端包。

## 本次验证

TypeScript 检查、Vite 生产构建、Maven 打包及现有 47 项后端测试（分布于 14 个测试类）通过；其中 `PgVectorDatabaseTest` 需设置 `RAG_TEST_DB_URL` 环境变量才会执行。Chrome 使用模拟接口验证登录、历史加载、新建与发送、切换、确认删除、退出、发送失败恢复、Markdown 安全处理，以及 1440px / 390px 排版。模拟接口测试不等同于真实数据库、邮件及模型联调。

前后端分离后再次通过 `mvn clean package`，并检查 JAR 中不含网页资源、旧 `target/classes/static` 已清除。Vite dev/preview 均已用独立模拟 API 服务验证静态文件加载、代理目标覆盖、登录 Cookie 往返、自定义请求头，以及 401/403/404 状态不被首页替代；前端构建没有重新生成后端 `static`。本机未安装 Nginx，生产示例需在部署环境执行 `nginx -t` 并联调。

当前生产主包约 1.05 MB（gzip 约 340 KB），Vite 提示可继续拆包优化。2026-11-23 的 `npm audit --omit=dev` 报告 4 项 low、无中高危项，均来自组件库的 KaTeX / Mermaid 传递依赖链；没有强制降级 Ant Design X 或跨次版本覆盖依赖。升级上游后应重新审计。
