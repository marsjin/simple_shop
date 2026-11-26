# Simple Shop · 极简商城

一个面向小体量零售场景的轻量商城系统，包含 **商城前台**、**管理后台** 与 **Spring Boot API**。
采用前后端分离结构，支持商品 SKU、库存流水、购物车、多商品下单、角色菜单权限等能力。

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

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 21、Spring Boot 3.3、MyBatis-Plus、MySQL 8 |
| 认证 | JWT（jjwt）、BCrypt |
| 前台 | Vue 3、Vite、Vant |
| 后台 | Vue 3、Vite、Element Plus |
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
├── sql/                   # 建库、账号与演示数据脚本
├── docs/prd/              # PRD 文档（v1.0 / v1.1）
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

可选：导入演示数据（会清空业务表，请勿用于有真实数据的库）

```bash
mysql -usimple_shop -p simple_shop < sql/demo_data.sql
mysql -usimple_shop -p simple_shop < sql/demo_data_batch2.sql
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
```

## 默认账号

| 入口 | 账号 | 密码 / 验证码 |
|---|---|---|
| 管理后台 | `admin` | `admin123`（首次启动自动创建） |
| 商城前台 | 任意手机号 | 验证码 `123456`（本地开发） |

> 演示用户 `13800001111` 含收货地址，便于体验下单流程。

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
- **权限模型**：角色 → 菜单（`menus`）→ 接口权限码；超级管理员绕过校验。

## 文档

- [PRD v1.0](docs/prd/PRD-v1.0.html)
- [PRD v1.1](docs/prd/v1.1/prd-v1.1.html)

## License

[MIT](LICENSE)
