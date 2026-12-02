# SimpleShop 智能客服引擎

阶段 2 实现：**本地知识召回 + 动态取数渲染**，无 LLM、无向量库、不写业务数据。

## 目录

```
chat-service/
├── app/
│   ├── config.py          环境变量（知识目录、绑定表、后端地址、阈值）
│   ├── knowledge.py       知识库加载 + mtime 热重载
│   ├── matcher.py         归一化 + 三级打分召回
│   ├── backend_client.py  只读 HTTP 客户端：JWT 透传 + X-Caller + 写操作拦截
│   ├── renderer.py        占位符取数、derive 规则、fallback/handoff
│   ├── models.py          请求/响应模型
│   ├── logging_config.py  app.log / access.log 分离、traceId 注入
│   ├── access_log.py      ASGI 访问日志中间件（脱敏 + 截断）
│   └── main.py            FastAPI 路由：health / hot / message
├── tests/
│   ├── test_matcher.py    39 条问法 + 全量 alias 自测（8 项）
│   └── test_renderer.py   取数/渲染/安全边界自测（14 项）
├── requirements.txt
└── Dockerfile
```

## 本地运行

```bash
python3 -m pip install -r chat-service/requirements.txt
PYTHONPATH=chat-service python3 -m uvicorn app.main:app --reload --port 8000
```

Docker 构建（知识库与绑定表不进镜像，由 compose 只读挂载）：

```bash
docker build -t simple-shop-chat-service chat-service
```

阶段 4 接入 compose 时，把整个 `docs/chatbot` 挂到 `/app/chatbot`，并设置
`KNOWLEDGE_DIR=/app/chatbot/knowledge`，绑定表会自动定位到 `/app/chatbot/bindings/dynamic-bindings.json`。

## 环境变量

| 变量 | 默认值 | 说明 |
|---|---|---|
| `KNOWLEDGE_DIR` | `<repo>/docs/chatbot/knowledge` | 知识 JSON 目录（热重载） |
| `BINDINGS_FILE` | `<KNOWLEDGE_DIR 的上级>/bindings/dynamic-bindings.json` | 绑定表；改动需重启服务 |
| `BACKEND_URL` | `http://backend:8080` | 现有 Spring Boot 地址 |
| `MATCH_THRESHOLD` | `55` | 命中阈值，低于此值转人工兜底 |
| `HOST` / `PORT` | `0.0.0.0` / `8000` | 监听地址 |
| `LOG_LEVEL` | `INFO` | 日志级别，生产可设 `warn` |
| `LOG_PATH` | `<chat-service>/logs` | 日志目录 |
| `HTTPX_LOG_LEVEL` | `WARNING` | httpx 依赖日志降噪 |

## 自测

共 22 项，`test_matcher.py` 只需标准库，`test_renderer.py` 需要 httpx：

```bash
PYTHONPATH=chat-service python3 -m unittest discover -s chat-service/tests -v
```

验收点：
- 39 条标准问法与全量 alias 100% 命中自身；按 `domain` 隔离跨域同名条目
- 运费规则三种分支、状态映射与下一步提示、自动确认天数、客服联系方式
- 空值/取数失败走 fallback；无 fallback 触发 handoff；订单类缺订单号直接转人工
- 只读约束：POST、`/api/admin/`、外部域名一律拒绝；JWT 与 `X-Caller: chatbot` 确实透传

## API

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/chat-api/health` | 健康检查，返回加载条目数 |
| GET | `/chat-api/hot` | P0 热点问题，首屏快捷按钮 |
| POST | `/chat-api/message` | 单轮问答 |

请求：

```json
{ "message": "我的订单到哪一步了？", "context": { "orderNo": "202611180001" } }
```

带 `Authorization: Bearer <token>` 时视为已登录。服务**不解析、不校验 JWT**，只做两件事：按令牌是否存在决定可见条目；原样透传给后端，由 Spring Boot 做真实鉴权。订单号优先取 `context.orderNo`，消息中若出现 12–20 位数字也会识别。

响应关键字段：`reply`、`matchedId`、`score`、`handoff`、`handoffReason`、`quickReplies`、`needLogin`、`rendered`。动态条目渲染成功后 `rendered=true`；数据不可用时 `rendered=false` 且 `handoff=true`，回复不带花括号占位符。

## 日志

- **两类文件**：`access.log`（每次 HTTP 请求一行：方法、路径、状态码、耗时、traceId、caller、query、脱敏后的请求/响应正文）与 `app.log`（业务/异常）；两者均为 50MB 滚动、保留 30 份。所有请求（含 `health` / `hot` 探测）都会逐条记录。
- **三段串联**：前端 `shop-web/src/api/chat.js` 每次请求生成 16 位 `X-Trace-Id` 并携带 `X-Caller: h5`；客服中间件有值则原样使用、否则自动生成，写入上下文；客服调后端时把同一个 traceId 继续透传给 Spring Boot（`X-Trace-Id`）。于是一次咨询在「前端 → 客服 → 后端」三段日志用同一个 traceId 串联。
- **节点日志**：访问日志与 `main/matcher/renderer/backend_client/knowledge` 的关键节点日志带同一个 traceId；请求参数（`message`、`context`、query）与返回参数（响应正文）均逐条打印。
- **调用方**：前端请求标识 `h5`（中间件默认），客服引擎调后端时固定 `chatbot`（覆盖透传值），后端可据此区分来源。
- **脱敏**：密码/token/验证码字段与 11 位手机号打码；正文截断 4000 字符；`Authorization` 头不写日志。
- **目录**：默认 `<chat-service>/logs`，已加入 `.gitignore`；用 `LOG_PATH` 可改（容器内建议挂卷持久化）。

## 安全边界

- **只读**：`assert_read_only()` 在客户端层拒绝任何非 GET 请求与 `/api/admin/` 路径；绑定表里的 `order.preview`（POST）不会被调用
- **不越权**：顾客侧只加载 23 条 customer 条目；订单接口必须带用户令牌，客服没有服务账号
- **不透内部信息**：后端错误详情不进回复；只渲染答案中实际引用的占位符
- **资金类转人工**：售后分类与条目 `handoff` 配置会在回复中附带客服联系方式，客服不做退款承诺

## 本阶段对知识库的一处修正

核对真实后端响应后，修正了 `docs/chatbot/bindings/dynamic-bindings.json`：

- `/api/products` 返回 `PageResult`（`list` / `total`）而非数组，`product.list` 改为取 `total` 与 `list`
- 商品详情库存字段是 `skus[].stock`，不是 `inventories[].stock`
- 为 `derive` 类占位符补 `fields` 声明，明确取数来源；`address.count` 补 `path: "$"`

## 阶段 2 边界（明确未做）

- 店主侧 16 条 admin 知识不对外；`admin.*` 绑定虽已实现规则，但 H5 不暴露
- 无多轮上下文；compose 与 Nginx 接入已在阶段 4 完成（见下）
- 后端 `ApiLogFilter` 已记录 `X-Caller` 并用 traceId 串联（见后端日志方案）
- 固定验证码与默认管理员密码两项风险仍未修（用户决定暂缓）

## 阶段 3 已实现（shop-web）

| 文件 | 改动 |
|---|---|
| `src/api/chat.js` | 独立 axios 实例指向 `/chat-api`，复用 `shop_token` 透传 JWT |
| `src/views/Chat.vue` | 消息气泡、P0 快捷提问、登录引导、人工客服联系方式卡片、固定输入栏 |
| `src/router/index.js` | 新增 `/chat`，**不设 auth**：公开问题未登录可问，订单类由引擎按令牌过滤 |
| `src/components/TabBar.vue` | 新增「客服」入口 |
| `src/views/OrderDetail.vue` | 状态卡加「联系客服」，跳 `/chat?orderNo=<订单号>` |
| `vite.config.js` | 开发代理 `/chat-api` → `localhost:8000` |

生产环境的 `/chat-api/` 反代见下方阶段 4。`npm run build` 已验证通过。

## 阶段 4 已实现（部署编排与端到端联调）

**`docker-compose.yml` 新增 `chat-service`**：镜像由 `./chat-service` 构建；`./docs/chatbot` 以 `:ro` 挂到 `/app/chatbot`，`KNOWLEDGE_DIR=/app/chatbot/knowledge` 让绑定表自动定位；只绑定回环 `${CHAT_PORT:-18086}`，对外入口统一走 shop-web；附 `urllib` 健康检查。`shop-web` 增加对客服服务的依赖。

**`shop-web/nginx.conf` 新增 `/chat-api/` 反代**：`^~` 前缀匹配，置于静态资源正则之前；`proxy_pass http://chat-service:8000` 末尾**不带斜杠**以保留 `/chat-api/` 前缀（否则引擎收不到 `/chat-api/message`）；显式透传 `Authorization` 头。

**`.env.example`** 新增 `CHAT_PORT=18086`（仅回环调试）。

部署顺序不变：`cp .env.example .env` 填好必填项后 `docker compose up -d --build`。改知识库 JSON 只需改宿主机文件，引擎按 mtime 热重载。

**联调结果**（本机无 Docker/nginx，采用静态配置校验 + 真实 HTTP 链路模拟）：compose 与 Nginx 配置静态校验全过；模拟前端代理 → 客服引擎 → 假 Spring Boot 的 10 个场景全部符合预期，含运费三分支渲染、自动确认 7 天、订单状态与物流、未登录引导、售后转人工、店主域不外泄；`X-Caller: chatbot` 与用户 JWT 均确认透传到后端。22 项单测复跑通过。
