# Simple Shop · 极简商城

一个面向小体量零售场景的轻量商城系统，包含 **商城前台**、**管理后台**、**Spring Boot API** 与 **智能客服引擎**。
采用前后端分离结构，支持商品 SKU、库存流水、购物车、多商品下单、角色菜单权限等能力；
客服引擎基于本地知识库与只读取数，回答中的运费、库存、订单状态均为实时值，不依赖大模型。

## 功能概览

**商城前台（H5）**
- 首页三级分类导航、商品列表与详情
- SKU 规格选择（规格独立价格与库存）
- 购物车、多商品结算、地址管理、订单查询
- 移动端优先布局，桌面端居中 480px 手机视窗

**管理后台**
- 商品管理（SKU 编辑）、三级分类树
- 订单管理、用户管理
- 库存管理与库存流水（期初 / 入库 / 扣减 / 返还 / 盘点）
- 店铺设置、账号管理、角色权限、菜单维护
- 访问日志（页面访问 + 接口入参/出参）

**智能客服（H5）**
- 本地知识召回 + 动态取数渲染，无需 LLM 与向量库，回答可溯源
- 顾客侧 6 类 29 条问答：商品、支付、订单、售后、账户、政策
- 实时查询运费规则、支付超时、自动确认天数、商品规格与库存、订单状态与金额、物流单号
- 业务查询：分类列表、分类下商品联查、订单列表与待处理统计、购物车、账号资料（手机号打码）
- 按上一问动态生成后续问题，点击可直接带入商品上下文继续查询
- 售后与资金类自动转人工；店主侧 16 条知识不对外暴露

## 功能截图

### 商城前台（H5 · 移动端优先）

首页三级分类导航 + 瀑布商品列表，点击进入商品详情页选择 SKU 规格（独立价格与库存），底部购物车/订单/我的 Tab。

| 首页 | 商品详情（SKU 选择） | 购物车 |
|------|------|------|
| ![首页](docs/screenshots/shop-homepage.jpg) | ![商品详情](docs/screenshots/shop-product-detail.jpg) | ![购物车](docs/screenshots/shop-cart.jpg) |

### 管理后台（Element Plus）

侧边栏 10 个业务菜单，商品管理、三级分类树、订单/用户/库存/权限一应俱全。

| 商品管理 | 分类管理（三级树） | 登录页 |
|------|------|------|
| ![商品管理](docs/screenshots/admin-products.jpg) | ![分类管理](docs/screenshots/admin-categories.jpg) | ![登录页](docs/screenshots/admin-login.jpg) |

### 智能客服（H5）

回答里的分类数量、商品清单、库存都是实时查库的结果；每条回答下方会根据当前条目推荐下一步可能问的问题，带商品名的推荐点击后可直接查询该商品库存。

| 客服首屏（热点问题） | 分类下商品联查 + 动态推荐 |
|------|------|
| ![客服首屏](docs/screenshots/chat-home.png) | ![动态推荐](docs/screenshots/chat-dynamic-followups.png) |

> 线上演示：https://shop.brandex.top · https://admin.shop.brandex.top （体验账号请联系作者获取）

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 21、Spring Boot 3.3、MyBatis-Plus、MySQL 8 |
| 认证 | JWT（jjwt）、BCrypt |
| 前台 | Vue 3、Vite、Vant |
| 后台 | Vue 3、Vite、Element Plus |
| 客服 | Python 3.11、FastAPI、httpx（本地匹配，无 LLM） |
| 部署 | Docker Compose（MySQL + Nginx） |
| CI | GitHub Actions |

## 目录结构

```
simple_shop/
├── backend/               # Spring Boot API
│   └── src/main/java/com/simpleshop
│       ├── common/        # 通用组件（JWT、拦截器、日志过滤器等）
│       ├── controller/    # 前台接口
│       ├── controller/admin/  # 后台接口
│       ├── entity/ mapper/ service/
│       └── ...
├── shop-web/              # 商城前台（H5）
├── admin-web/             # 管理后台
├── chat-service/          # 智能客服引擎（FastAPI）+ 知识库/绑定表
│   └── chatbot/           # 客服知识条目与动态取数绑定表（单一数据源）
├── docs/prd/              # PRD 文档（v1.0 / v1.1）
├── docs/screenshots/      # 功能截图
├── docker-compose.yml     # 一键部署编排
├── .env.example           # 部署环境变量模板
└── .github/workflows/     # CI
```

## 快速开始

### 1. 环境要求

- JDK 21+、Maven 3.9+
- Node.js 18+（推荐 20）
- MySQL 8.0+

### 2. 初始化数据库

以 **root**（或具备 DDL 权限的账号）执行：

```bash
mysql -uroot -p < sql/schema.sql       # 建库建表 + 最小示例数据
mysql -uroot -p < sql/create_user.sql  # 创建最小权限业务账号（先修改脚本里的密码占位符）
```

升级已有数据库（全新安装无需执行）：`sql/schema.sql` 已包含全部表结构，按需从中单独执行缺失表的建表语句即可，例如定时任务分布式锁表 `shedlock`。

可选：导入演示数据（会清空业务表，请勿用于有真实数据的库）。
演示数据引用的商品图片已随仓库提供（`backend/uploads/demo/`），导入后即可正常显示。

```bash
mysql -usimple_shop -p simple_shop < sql/demo_data.sql
mysql -usimple_shop -p simple_shop < sql/demo_data_batch2.sql
mysql -usimple_shop -p simple_shop < sql/demo_data_batch3.sql
```

### 3. 配置后端

```bash
cd backend/src/main/resources
cp application-local.yml.example application-local.yml
```

在 `application-local.yml` 中填写数据库密码与 JWT 密钥（至少 32 位，可用 `openssl rand -base64 36` 生成）。

支持的环境变量：

| 变量 | 说明 | 默认值 |
|---|---|---|
| `SERVER_PORT` | 服务端口 | `8080` |
| `DB_URL` | JDBC 连接串 | 本机 `simple_shop` 库 |
| `DB_USERNAME` | 数据库账号 | `simple_shop` |
| `DB_PASSWORD` | 数据库密码 | 无（必须提供） |
| `JWT_SECRET` | JWT 密钥 | 无（必须提供） |
| `UPLOAD_DIR` | 上传目录 | `./uploads` |
| `SPRING_PROFILES_ACTIVE` | 激活配置 | `local` |

### 4. 启动

```bash
# 后端
mvn -f backend/pom.xml spring-boot:run

# 商城前台（http://localhost:5173）
npm ci --prefix shop-web && npm run dev --prefix shop-web

# 管理后台（http://localhost:5174）
npm ci --prefix admin-web && npm run dev --prefix admin-web

# 智能客服（http://localhost:8000，前端经 /chat-api 代理访问）
python3 -m pip install -r chat-service/requirements.txt
PYTHONPATH=chat-service BACKEND_URL=http://127.0.0.1:8080 \
  python3 -m uvicorn app.main:app --port 8000
```

## Docker Compose 部署

适合在服务器上一键拉起整套系统（MySQL + 后端 + 前台 + 后台），无需本机安装 JDK/Node。

### 1. 准备环境变量

```bash
cp .env.example .env
```

至少修改 `.env` 中三项：

| 变量 | 作用 |
|---|---|
| `MYSQL_ROOT_PASSWORD` | MySQL root 密码，仅容器初始化与运维使用 |
| `DB_PASSWORD` | 业务账号密码，后端连接数据库使用 |
| `JWT_SECRET` | 登录令牌签名密钥，至少 32 位；变更后所有已登录用户会失效 |

### 2. 构建并启动

```bash
docker compose up -d --build
docker compose ps
```

### 3. 访问

| 服务 | 地址 |
|---|---|
| 商城前台 | http://localhost:18081 |
| 管理后台 | http://localhost:18082（`admin` / `admin123`） |
| 后端 API | http://127.0.0.1:18085/api（仅本机可访问） |
| MySQL | 默认不暴露（如需排查，见下方端口规划） |

端口规划（已避开服务器上 80/443/8080/3306/3000/3001/8888/18080/18083 等占用）：

| 服务 | 宿主机端口 | 说明 |
|---|---|---|
| shop-web | 18081 | 商城前台入口 |
| admin-web | 18082 | 管理后台入口 |
| backend | 18085（仅 127.0.0.1） | 便于本机调试，不对外暴露 |
| mysql | 不映射 | 仅 Compose 内部网络；需要客户端连接时改为 `127.0.0.1:13306` |

均可通过 `.env` 中的 `SHOP_PORT`、`ADMIN_PORT`、`BACKEND_PORT` 调整。

### 4. 常用运维命令

```bash
docker compose logs -f backend     # 查看后端日志
docker compose restart backend     # 重启后端
docker compose down                # 停止并删除容器（保留数据）
docker compose down -v             # 连同数据卷一起删除（会清空数据库与上传文件）
```

### 配置说明

**`docker-compose.yml`**
- `mysql`：数据库容器。`MYSQL_DATABASE` / `MYSQL_USER` / `MYSQL_PASSWORD` 会在数据目录为空时自动创建业务库与账号；挂载 `sql/schema.sql` 到 `/docker-entrypoint-initdb.d/`，实现首次启动自动建表与最小示例数据。
- `healthcheck`：用 `mysqladmin ping` 判断数据库就绪，`backend` 通过 `depends_on.condition: service_healthy` 等待其真正可用，避免启动时序导致的连接失败。
- `backend`：`DB_URL` 使用服务名 `mysql` 而非 `localhost`；`DB_PASSWORD`、`JWT_SECRET` 由环境变量注入，仓库中不含真实凭据。
- `volumes`：`mysql-data` 持久化数据库，`uploads` 持久化上传图片，重建容器不丢数据。
- `restart: unless-stopped`：异常退出或服务器重启后自动拉起。

**`backend/Dockerfile`**
- 多阶段构建：`maven` 阶段编译打包，运行阶段只保留 JRE，镜像更小。
- 先 `COPY pom.xml` 再下载依赖，利用层缓存减少重复构建时间。
- 以非 root 用户 `app` 运行，降低容器安全风险。
- `.dockerignore` 排除 `application-local.yml`，防止本地真实密码被打进镜像。

**前端 Dockerfile + nginx.conf**
- `node` 阶段 `npm ci && npm run build`，运行阶段用 Nginx 托管 `dist`。
- `try_files $uri $uri/ /index.html`：单页应用刷新 `/cart` 等路由不会 404。
- `location ^~ /api/` 与 `/uploads/` 反向代理到 `backend:8080`，因此前端无需改代码、也不存在跨域问题。
- `gzip` 与静态资源长缓存降低带宽、提升加载速度。

### 初始化与演示数据

- 首次启动且 `mysql-data` 为空时，仅执行 `schema.sql`。
- 如需演示数据，在容器启动后手动导入：

```bash
docker compose exec -T mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' < sql/demo_data.sql
docker compose exec -T mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' < sql/demo_data_batch2.sql
docker compose exec -T mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' < sql/demo_data_batch3.sql
```

> demo 商品图片已打包进后端镜像（`/app/uploads/demo/`），无需额外拷贝。

## 默认账号

| 入口 | 账号 | 密码 / 验证码 |
|---|---|---|
| 管理后台 | `admin` | `admin123`（首次启动自动创建，超级管理员） |
| 商城前台 | 任意手机号 | 验证码 `123456`（本地开发） |

> 演示用户 `13800001111` 含收货地址，便于体验下单流程。

### 角色体系

系统内置两个角色（定义见 `sql/schema.sql`，不在代码中硬编码）：

| 角色 | 编码 | 可访问菜单 |
|---|---|---|
| 超级管理员 | `SUPER_ADMIN` | 全部 10 个菜单 |
| 店长 | `SHOP_MANAGER` | 商品 / 分类 / 订单 / 用户 / 库存 / 店铺设置 / 访问日志（不含账号/角色/菜单管理） |

### 对外分享用的店长账号

为避免泄露超管权限，对外演示建议使用店长级账号。`shop` 分享账号**不在代码中自动创建**，由超管手动建立：

1. 超管登录后台 → **账号管理** → **新增管理员**
2. 登录名填 `shop`，密码设为 `admin123`，显示名填 `店长`
3. **角色** 多选勾选「店长」，保存

> 现有数据库若为升级前部署（缺少 SHOP_MANAGER 角色），请先从 `sql/schema.sql` 的 `roles` 与 `role_menus` 初始化语句中单独执行店长角色及其菜单授权，再创建账号。全新安装则无需此步骤。

## 测试与构建

```bash
mvn -f backend/pom.xml test          # 后端单元测试
mvn -f backend/pom.xml -DskipTests package
npm run build --prefix admin-web
npm run build --prefix shop-web
```

CI 见 [.github/workflows/ci.yml](.github/workflows/ci.yml)：后端跑单元测试，两个前端分别 `npm ci && npm run build`。

## 设计说明

- **库存唯一来源**：`inventories` 按 `sku_id` 记录可售库存，商品库存展示由实时汇总得出，不冗余存储。
- **库存流水幂等**：`inventory_logs` 以 `(biz_type, biz_no, sku_id, type)` 唯一键保证取消/返还不会重复记账。
- **分类三级树**：商品只能绑定末级分类；`show_in_nav` 控制是否在前台导航展示。
- **权限模型**：角色 → 菜单（`menus`）→ 接口权限码；超级管理员绕过校验。权限码按接口前缀登记在 `AuthInterceptor`，未登记的接口前缀默认拒绝（403），新增模块必须显式登记。
- **接口限流**：验证码（IP 3 次/分 + 手机号 10 次/时）、用户登录（IP 10 次/分）、后台登录（IP 5 次/分）、下单（用户 20 次/分）；超限返回 HTTP 429 与 `Retry-After`。计数当前为单机内存实现，多实例可替换 `RateLimitStore` 的 Redis 实现。
- **定时任务**：订单超时取消与自动确认收货使用 ShedLock 数据库行锁，多实例部署时同一任务只会被一个实例执行。
- **订单号**：`yyyyMMddHHmmss + 6 位随机数`；唯一键冲突时换号重试 3 次，事务外重试避免回滚后的脏状态。

## 文档

- 接口文档（springdoc）：本地启动后端后访问 http://localhost:8080/swagger-ui.html ，JSON 为 `/v3/api-docs`；生产可设 `API_DOCS_ENABLED=false` 关闭
- [项目阶段性介绍](docs/项目阶段性介绍.md)
- [智能客服引擎说明](chat-service/README.md)
- [客服知识库说明](chat-service/chatbot/README.md)
- [PRD v1.0](docs/prd/PRD-v1.0.html)
- [PRD v1.1](docs/prd/v1.1/prd-v1.1.html)

## License

[MIT](LICENSE)
