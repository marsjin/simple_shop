# SimpleShop 智能客服知识库

面向商城前台（顾客）与后台（店主）的结构化知识库，供智能客服引擎检索、取数、渲染答案。知识条目为 JSON，机器可读、人工可维护；动态答案不写死在文本里，而是绑定现有后端接口。

## 目录结构

```
chat-service/chatbot/
├── README.md                       本说明
├── schema/
│   └── entry.schema.json           单条知识的 JSON Schema（校验用）
├── knowledge/
│   ├── customer.json               顾客侧知识条目（6 类 29 条）
│   └── admin.json                  店主侧知识条目（4 类 16 条）
└── bindings/
    └── dynamic-bindings.json       动态占位符 → API / 字段映射
```

## 三域架构

| 域 | 文件 | 回答对象 | 核心原则 |
|---|---|---|---|
| 顾客侧知识域 | `knowledge/customer.json` | H5 买家 | 只调用前台公开接口；订单类必须校验本人身份 |
| 店主侧知识域 | `knowledge/admin.json` | 后台操作员 | 可调用 `/api/admin/*`，需 ADMIN 令牌 |
| 实时数据接入层 | `bindings/dynamic-bindings.json` | 客服引擎 | 会变的答案一律查库，不写死在文本中 |

静态 FAQ 回答规则，动态查询回答状态，两者用 `{占位符}` 组合。例如订单进度：静态话术「订单 {orderNo} 当前状态：{status}」+ 动态绑定 `order.status`。

## 分类目录

### 顾客侧（domain=customer）

| 分类键 | 中文 | 内容边界 |
|---|---|---|
| `product` | 商品与选购 | 在售商品、规格、价格、库存 |
| `payment` | 下单与支付 | 线下转账、凭证、运费、支付超时 |
| `order` | 订单与物流 | 订单进度、状态、物流单号、自动确认 |
| `after_sale` | 售后与退换 | 取消、退款、取消申请、改地址 |
| `account` | 账户与地址 | 验证码登录、地址管理、登录有效期 |
| `policy` | 店铺政策 | 客服联系、发票、配送范围 |

### 店主侧（domain=admin）

| 分类键 | 中文 | 内容边界 |
|---|---|---|
| `product_stock` | 商品与库存管理 | 上架下架、库存调整、低库存预警 |
| `order` | 订单处理 | 确认收款、发货、取消申请 |
| `permission` | 系统与权限 | 管理员账号、角色菜单、禁用启用 |
| `setting` | 店铺设置 | 运费、超时、收款码、日志 |

## 单条知识 Schema

完整定义见 `schema/entry.schema.json`，必填字段如下：

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | string | `C-` 顾客 / `A-` 店主 + 分类缩写 + 三位序号 |
| `domain` | enum | `customer` 或 `admin` |
| `category` | string | 上表分类键 |
| `priority` | enum | `P0` / `P1` / `P2` |
| `question` | string | 标准问法 |
| `aliases[]` | string[] | 同义问法，用于意图召回 |
| `match_patterns[]` | string[] | 可选，带 `*` 的通配问法，兼容分类名插入等语序变化 |
| `follow_ups[]` | array | 可选，回答后的推荐问题；元素为条目 ID 或 `{id, template, context}` |
| `answer` | string | 答案正文，支持 `{占位符}` |
| `answer_type` | enum | `static` / `dynamic` / `template` |
| `data_binding` | string\|array\|null | 占位符数据源键，指向 dynamic-bindings.json |
| `required_auth` | string | `public` / `USER` / `ADMIN` |
| `status` | enum | `published` / `draft` / `archived` |
| `version` | integer | 每次改答案 +1 |
| `updated_at` | date | 最后维护日期 |
| `handoff` | object | 可选，转人工策略 |
| `notes` | string | 可选，来源与易错点 |

## 答案渲染流程

1. 意图匹配：用 `question` + `aliases` + `match_patterns` 召回候选条目。
2. 权限校验：`required_auth` 不满足时，顾客侧引导登录，店主侧拒绝调用管理端接口。
3. 取数：`answer_type` 为 `template` / `dynamic` 时，按 `data_binding` 查 `dynamic-bindings.json`，调用对应接口。
4. 渲染：把 `{}` 占位符替换为实际值；取数失败用 `fallback`，无 fallback 则触发 `handoff` 转人工。
5. 安全兜底：禁止把后台接口路径、数据库表名、内部字段名返回给顾客。

## 数据来源映射

| 来源 | 产出知识 |
|---|---|
| `docs/prd/PRD-v1.0.html`、`docs/prd/v1.1/` | 业务流程、状态机、售后规则 |
| `OrderServiceImpl` / `InventoryServiceImpl` | 订单状态流转、库存扣减返还、金额计算 |
| `AuthInterceptor` / `PermissionService` | RBAC 权限点、登录态要求 |
| `sql/schema.sql` 的 `shop_settings` | 运费、支付超时、自动确认天数（动态读取） |
| `sql/demo_data*.sql` | 商品/分类样例，冷启动测试用 |

## 维护流程

1. **新增**：在对应 JSON 的 `entries` 数组追加，ID 按分类序号递增，先设 `status: "draft"`。
2. **校验**：`python3 -m json.tool <file> > /dev/null` 验 JSON 语法；`version` 从 1 起，改答案时 +1。
3. **测试**：用 `aliases` 中的问法跑一轮召回，确认命中唯一条目；动态条目用演示账号验证取数。
4. **上线**：把 `status` 改为 `published`，更新 `updated_at`。
5. **下线**：不要删除条目，改为 `archived` 保留历史。

## 落地优先级

| 级别 | 条目 | 原因 |
|---|---|---|
| P0 | 订单进度、取消退款、支付凭证、运费、支付超时、低库存、确认收款、发货、运费/收款码设置 | 高频且规则固定，收益最大 |
| P1 | 商品库存、地址账户、物流、自动确认、上架下架、账号权限 | 中频，需动态取数 |
| P2 | 发票、配送范围、发票政策、菜单配置、访问日志 | 低频，多数直接转人工 |

## 上线前必须处理的风险

> 以下为现有系统事实，知识库不能掩盖，必须在客服上线前修复：

1. **固定验证码**：`AuthServiceImpl.DEV_CODE` 当前为演示固定值，任何人可登录任意账号。顾客侧 `C-USER-001` 已注明，生产环境必须接入短信服务。
2. **默认管理员**：`AdminDataInitializer` 启动时创建 `admin / admin123` 超级管理员并写入日志。首次部署后必须立即改密。
3. **订单越权**：客服引擎调用订单接口时必须透传用户登录态，禁止用服务账号批量查询他人订单。
4. **售后口径**：退款、退货涉及资金，条目统一配置 `handoff` 转人工，客服不做承诺。
