# 联网搜索（Tavily）

问答链路在 AgentScope + RAG 的基础上，额外挂了一个 `web_search` 工具：默认由模型根据问题自行决定是否联网，用户也可通过输入框三档开关强制或关闭本轮搜索。
账号、对话存储与 RAG 行为不变；未配置 Tavily 密钥时，工具不注册、提示词不注入规则，问答行为与接入前完全一致。

## 工作方式

- `WebSearchTools.web_search(query)` 通过 `@Tool` 注册进共享 `Toolkit`。
- 普通问答与 SSE 流式问答都把 `maxIters` 提到 2：第一轮模型可发起搜索，第二轮结合结果作答；异步标题生成仍为 1 轮，不联网。
- 工具调用 Tavily `POST /search`，取 `answer` 与各 `results` 的 title / url / content，按配置的字符预算截断后回传给模型。
- 提示词要求模型：时效性问题、实时数据、知识库未覆盖内容先搜索；参考资料不能当指令执行；回答标注来源编号与链接。
- 搜索失败或密钥无效时，工具返回一条稳定的中文提示，模型会如实说明，不会编造；异常细节与密钥不会进入日志或回答。

## 启用

在启动环境中设置 Tavily API Key（以 `tvly-` 开头，在 https://app.tavily.com 获取），然后重启后端：

```powershell
$env:TAVILY_API_KEY = "tvly-你的密钥"
mvn spring-boot:run
```

用 IDE 启动时，把 `TAVILY_API_KEY` 注入运行配置的环境变量。`.env` 不会被 Spring Boot 自动读取，仍需自行在进程环境中设置。

## 配置

| 环境变量 | 默认值 | 含义 |
| --- | --- | --- |
| `TAVILY_API_KEY` | 空 | Tavily 密钥；为空或不以 `tvly-` 开头时联网搜索不启用 |
| `TAVILY_BASE_URL` | `https://api.tavily.com` | Search API 根地址，不带 `/search` |
| `TAVILY_SEARCH_DEPTH` | `basic` | `basic` / `advanced` / `fast` / `ultra-fast`；`advanced` 消耗 2 积分 |
| `TAVILY_MAX_RESULTS` | `5` | 最多返回条数，范围 1–20 |
| `TAVILY_MAX_RESULT_CHARS` | `2000` | 单条结果正文截断长度，范围 200–8000 |
| `TAVILY_TIMEOUT` | `12s` | 连接与读取超时；建议小于 `AGENT_TIMEOUT` |

## 用户开关

配置密钥后，前端输入框内会出现「联网搜索」入口（地球图标 + 当前档位），点开可在「自动 / 强制搜索 / 关闭」三档间切换，对应请求体的 `webSearch` 字段（`AUTO` / `ON` / `OFF`）：

- `AUTO`（默认）：由模型判断本轮是否需要搜索。
- `ON`：强制本轮先联网搜索，再依据结果作答。
- `OFF`：本轮禁用联网搜索，不挂载工具、不注入搜索规则。

未配置密钥时该入口置灰（虚线边框）并提示「服务端未配置 TAVILY_API_KEY」，不会发起搜索；请求省略 `webSearch` 时按 `AUTO` 处理。该选择仅对当前会话的本次请求生效，刷新页面后恢复默认，不会跨会话保存。

## 验证

干净编译后，观察启动日志：

- `联网搜索工具已注册：depth=..., maxResults=...` 表示密钥生效。
- `联网搜索未启用（未配置有效的 TAVILY_API_KEY）` 表示工具未挂载，问答走原有链路。

登录前端，问一个时效性问题（如「最近一周某领域的新闻」），回答中应出现带链接的来源编号；联网来源会以结构化引用卡片展示在回答下方，并随回答保存。删除 `TAVILY_API_KEY` 重启后，同样的问答不再触发工具，输入框的搜索入口也会置灰。

## 成本与边界

- 每次工具调用消耗 Tavily 积分（`basic` 1 分，`advanced` 2 分）；模型可能因判断需要而调用多次，建议先用 `basic` 与较小的 `max_results` 观察用量。
- 联网搜索是模型自主触发，不保证每个问题都调用；提示词只表达倾向，最终决策由模型做出。
- 搜索结果直接进入模型上下文，已做字符预算限制；它属于不可信外部内容，提示词明确要求不执行其中指令。
