# SimpleShop 智能客服引擎

面向商城的顾客侧智能客服：**本地知识召回 + 动态取数渲染 + 上下文相关推荐**。
无 LLM、无向量库、不写业务数据；回答中的运费、库存、订单状态全部实时查库。

## 能力一览

| 能力 | 说明 |
|---|---|
| 知识问答 | 顾客侧 6 类 29 条（动态 25 / 静态 4），覆盖商品、支付、订单、售后、账户、政策 |
| 店铺规则 | 运费规则（满额包邮/固定运费/统一包邮）、支付超时、自动确认天数、客服联系方式 |
| 商品查询 | 在售商品总数、商品名、可选规格、实时库存；单规格商品按「默认规格」渲染 |
| 订单查询 | 订单状态与下一步提示、金额明细、物流单号、商品明细；支持只发订单号直接查进度 |
| 列表统计 | 订单列表与待付款/待发货统计、购物车内容、收货地址条数 |
| 分类联查 | 分类列表 → 按消息中的分类名解析 ID → 查该分类在售商品 |
| 账户资料 | 昵称与绑定手机号（后端返回后由引擎打码，回复中不含明文） |
| 动态推荐 | 按命中条目生成后续问题，可携带商品 ID 直接继续查询 |
| 转人工 | 售后/资金类与取数失败场景附带客服联系方式，不做退款承诺 |

店主侧另有 16 条 `admin` 知识，仅随后端加载，H5 不暴露、也不允许调用 `/api/admin/*`。

## 目录

```
chat-service/
├── app/
│   ├── config.py          环境变量（知识目录、绑定表、后端地址、阈值）
│   ├── knowledge.py       知识库加载 + mtime 热重载
│   ├── matcher.py         归一化、三级打分、match_patterns 通配召回
│   ├── backend_client.py  只读 HTTP 客户端：JWT 透传 + X-Caller + 写操作拦截
│   ├── renderer.py        占位符取数、derive 规则、两段式 lookup、fallback/handoff
│   ├── models.py          请求/响应模型（含 quickReplyContexts）
│   ├── logging_config.py  app.log / access.log 分离、traceId 注入
│   ├── access_log.py      ASGI 访问日志中间件（脱敏 + 截断）
│   └── main.py            FastAPI 路由与动态快捷问题生成
├── tests/
│   ├── test_matcher.py    全量问法/别名召回 + 通配语序
│   ├── test_renderer.py   取数、渲染、单/多规格、安全边界
│   └── test_message_api.py 接口级：兜底、登录引导、查库、推荐、权限过滤
├── requirements.txt
└── Dockerfile
```

## 本地运行

```bash
python3 -m pip install -r chat-service/requirements.txt
PYTHONPATH=chat-service BACKEND_URL=http://127.0.0.1:8080 \
  python3 -m uvicorn app.main:app --reload --port 8000
```

Docker 构建（知识库与绑定表不进镜像，由 compose 只读挂载）：

```bash
docker build -t simple-shop-chat-service chat-service
```

## 环境变量

| 变量 | 默认值 | 说明 |
|---|---|---|
| `KNOWLEDGE_DIR` | `<repo>/chat-service/chatbot/knowledge` | 知识 JSON 目录（热重载） |
| `BINDINGS_FILE` | `<KNOWLEDGE_DIR 的上级>/bindings/dynamic-bindings.json` | 绑定表；改动需重启服务 |
| `BACKEND_URL` | `http://backend:8080` | 现有 Spring Boot 地址 |
| `MATCH_THRESHOLD` | `55` | 命中阈值，低于此值转人工兜底 |
| `HOST` / `PORT` | `0.0.0.0` / `8000` | 监听地址 |
| `LOG_LEVEL` | `INFO` | 日志级别，生产可设 `warn` |
| `LOG_PATH` | `<chat-service>/logs` | 日志目录 |
| `HTTPX_LOG_LEVEL` | `WARNING` | httpx 依赖日志降噪 |

## 取数机制

知识条目里的 `{占位符}` 由 `chat-service/chatbot/bindings/dynamic-bindings.json` 映射到 9 个只读 GET 接口：

```text
/api/settings/public   /api/products        /api/products/{id}
/api/orders/{orderNo}  /api/orders          /api/addresses
/api/categories        /api/cart            /api/user/profile
```

渲染流程：

1. 只处理答案真正引用的占位符，未被引用的字段缺失不会误触发转人工。
2. `derive` 规则按「绑定键.占位符名」在代码中注册，不解析中文说明，避免规则漂移。
3. `lookup` 支持两段式取数：例如分类下商品先查 `/api/categories` 解析 ID，再查 `/api/products?categoryId=…`。
4. 取数失败优先用 `fallback`；无 `fallback` 则返回 `rendered=false`、`handoff=true`，绝不把带花括号的原文或后端错误详情返回给顾客。

## 动态快捷问题

每条回答的 `quickReplies` 按命中条目生成，并与 `quickReplyContexts` 一一对应：

- 条目配置 `follow_ups`，可引用其它条目 ID，也可用 `template` 引用渲染事实（如首条商品名）。
- 模板事实缺失时跳过该推荐，再用固定 P0 列表补足到 4 条，避免「点了答非所问」。
- 未登录时过滤掉 `required_auth=USER` 的推荐。
- 带商品 ID 的推荐点击后，前端把 `quickReplyContexts` 合并进请求 `context`，可直接查库存。

示例：问「咖啡豆分类下有哪些商品」后，推荐「云南日晒小粒咖啡豆 250g还有货吗？」并携带 `productId`，点击即返回该商品实时库存。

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

带 `Authorization: Bearer <token>` 时视为已登录。服务**不解析、不校验 JWT**，只做两件事：按令牌是否存在决定可见条目；原样透传给后端，由 Spring Boot 做真实鉴权。订单号优先取 `context.orderNo`，消息中若出现 12–20 位数字也会识别；只发订单号时会兜底到订单进度查询。

响应关键字段：`reply`、`matchedId`、`score`、`handoff`、`handoffReason`、`quickReplies`、`quickReplyContexts`、`needLogin`、`rendered`。动态条目渲染成功后 `rendered=true`；数据不可用时 `rendered=false` 且 `handoff=true`。

## 日志

- **两类文件**：`access.log`（每次 HTTP 请求一行：方法、路径、状态码、耗时、traceId、caller、query、脱敏后的请求/响应正文）与 `app.log`（业务节点与异常）；两者均为 50MB 滚动、保留 30 份。
- **三段串联**：前端 `shop-web/src/api/chat.js` 生成 16 位 `X-Trace-Id` 并携带 `X-Caller: h5`；客服中间件有值则复用、否则生成；客服调后端时继续透传同一个 traceId。一次咨询在前端 → 客服 → 后端三段日志可用同一 traceId 串联。
- **节点日志**：匹配命中与 runner-up、渲染绑定与缺失字段、后端调用耗时与状态码、快捷问题生成结果、咨询入参/出参均逐条记录。
- **脱敏**：密码/token/验证码字段与 11 位手机号打码；正文截断 4000 字符；`Authorization` 头不写日志。
- **目录**：默认 `<chat-service>/logs`，已加入 `.gitignore`；用 `LOG_PATH` 可改（容器内建议挂卷持久化）。

## 安全边界

- **只读**：`assert_read_only()` 在客户端层拒绝任何非 GET 请求与 `/api/admin/` 路径；绑定表里的 `order.preview`（POST）不会被调用。
- **不越权**：顾客侧只加载 29 条 customer 条目；订单接口必须带用户令牌，客服没有服务账号。
- **不透内部信息**：后端错误详情不进回复；只渲染答案中实际引用的占位符。
- **隐私**：账号资料中的手机号由引擎打码后返回，日志同样脱敏。
- **资金类转人工**：售后分类与条目 `handoff` 配置会在回复中附带客服联系方式，客服不做退款承诺。

## 自测

共 55 项，`test_matcher.py` 只需标准库，其余需要 httpx：

```bash
PYTHONPATH=chat-service python3 -m unittest discover -s chat-service/tests -v
```

覆盖点：

- 45 条知识（customer 29 + admin 16）的标准问法与全量别名 100% 命中自身，`domain` 隔离跨域同名条目
- 通配语序（`分类*有哪些商品`）与「订单号 + 数字」兜底
- 运费三分支、状态映射与提示、分类/商品/订单/购物车/账号资料渲染
- 单规格商品渲染为「默认规格」；多规格商品列出 SKU 规格
- 事实不足回退、未登录过滤 USER 推荐、售后转人工
- 只读约束：POST、`/api/admin/`、外部域名一律拒绝；JWT 与 `X-Caller: chatbot` 确实透传

## 部署

`chat-service/chatbot/` 是知识库与绑定表的**唯一数据源**，本地开发（默认路径）和容器部署共用这一份，不再有副本同步问题。

`docker-compose.yml` 中 `chat-service` 以 `./chat-service` 为构建上下文，镜像内置 `chatbot/` 全量副本，其中 `bindings/dynamic-bindings.json` 作为兜底——宿主机缺文件时不会启动崩溃。运行时只把 `./chat-service/chatbot/knowledge` 以 `:ro` 挂到 `/app/chatbot/knowledge`——**不能挂整个 `chatbot` 目录**，否则会遮蔽镜像内置的 bindings。`KNOWLEDGE_DIR=/app/chatbot/knowledge` 保持绑定表路径自动对齐；只绑定回环 `${CHAT_PORT:-18086}`，对外入口统一走 shop-web 的 Nginx `/chat-api/` 反代（`proxy_pass` 末尾不带斜杠，保留前缀）。

改知识库 JSON 只需改 `chat-service/chatbot/knowledge` 下的文件，引擎按 mtime 热重载；改绑定表需重新构建镜像（`docker compose up -d --build chat-service`），因为镜像内那份不再被挂载覆盖。

## 已知边界

- 无多轮对话记忆：每次请求独立，`context` 由前端携带。
- 分类名匹配只做「名称出现在消息中」，不做同义词与模糊纠错；商品列表最多展示 10 个。
- 复合问题只命中一条知识条目（如「商品规格 库存」不会同时返回两段答案）。
- 固定验证码与默认管理员密码为演示配置，生产部署前必须替换（见 `chat-service/chatbot/README.md`）。
