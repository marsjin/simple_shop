-- ============================================================
-- 极简商城 MVP 数据库结构
-- MySQL 8.0+ / utf8mb4
-- 状态约定见 PRD 第 3.3 节：
--   订单状态 0待付款 1待确认收款 2待发货 3已发货 4已完成 5已取消
-- ============================================================

CREATE DATABASE IF NOT EXISTS `simple_shop`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE `simple_shop`;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ------------------------------------------------------------
-- 管理员（店主本人，本期不区分运营/客服）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `admins`;
CREATE TABLE `admins` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `username`    VARCHAR(32)  NOT NULL COMMENT '登录名',
  `password`    VARCHAR(100) NOT NULL COMMENT 'BCrypt 密文',
  `name`        VARCHAR(32)  NOT NULL DEFAULT '' COMMENT '显示名',
  `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '1正常 0禁用',
  `token_version` INT        NOT NULL DEFAULT 0 COMMENT '令牌版本，改密/强制下线时 +1 使旧令牌失效',
  `last_login_at` DATETIME   NULL COMMENT '最近登录时间',
  `created_at`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_admin_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='管理员';

-- ------------------------------------------------------------
-- 用户（手机号即账号，不设会员等级）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `users`;
CREATE TABLE `users` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `phone`         VARCHAR(20) NOT NULL COMMENT '手机号，即登录账号',
  `nickname`      VARCHAR(32) NOT NULL DEFAULT '' COMMENT '昵称，可空',
  `status`        TINYINT     NOT NULL DEFAULT 1 COMMENT '1正常 0禁用',
  `token_version` INT         NOT NULL DEFAULT 0 COMMENT '令牌版本，改密/强制下线时 +1 使旧令牌失效',
  `last_login_at` DATETIME    NULL,
  `created_at`    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`       TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_phone` (`phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户';

-- ------------------------------------------------------------
-- 收货地址（每人最多 20 条，PRD 4.6）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `user_addresses`;
CREATE TABLE `user_addresses` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`       BIGINT UNSIGNED NOT NULL,
  `receiver_name` VARCHAR(20)  NOT NULL COMMENT '收货人',
  `receiver_phone` VARCHAR(20) NOT NULL COMMENT '收货手机号',
  `province`      VARCHAR(32)  NOT NULL DEFAULT '',
  `city`          VARCHAR(32)  NOT NULL DEFAULT '',
  `district`      VARCHAR(32)  NOT NULL DEFAULT '',
  `detail`        VARCHAR(120) NOT NULL COMMENT '详细地址',
  `is_default`    TINYINT      NOT NULL DEFAULT 0 COMMENT '1默认',
  `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_addr_user` (`user_id`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收货地址';

-- ------------------------------------------------------------
-- 分类（三级树，show_in_nav 控制前台导航展示）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `categories`;
CREATE TABLE `categories` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `parent_id`  BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '父级ID，0为根',
  `level`      TINYINT     NOT NULL DEFAULT 1 COMMENT '层级 1-3',
  `path`       VARCHAR(255) NOT NULL DEFAULT '/' COMMENT '路径，如 /1/4/9/',
  `name`       VARCHAR(32) NOT NULL,
  `sort`       INT         NOT NULL DEFAULT 0 COMMENT '越小越靠前',
  `show_in_nav` TINYINT    NOT NULL DEFAULT 0 COMMENT '1前台导航展示 0仅后台',
  `status`     TINYINT     NOT NULL DEFAULT 1 COMMENT '1显示 0隐藏',
  `created_at` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`    TINYINT     NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_category_sort` (`status`, `sort`),
  KEY `idx_category_parent` (`parent_id`, `sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品分类';

-- ------------------------------------------------------------
-- 商品
-- 价格：列表展示价，取最低 SKU 价；库存由 product_sku + inventories 维护
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `products`;
CREATE TABLE `products` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `category_id`   BIGINT UNSIGNED NOT NULL,
  `name`          VARCHAR(60)  NOT NULL,
  `cover_image`   VARCHAR(255) NOT NULL DEFAULT '' COMMENT '列表封面，取 images 首图',
  `images`        TEXT         NULL COMMENT 'JSON 数组，最多 9 张',
  `price`         DECIMAL(10,2) NOT NULL COMMENT '展示价（元），取最低 SKU 价',
  `sales`         INT          NOT NULL DEFAULT 0 COMMENT '累计销量（已确认收款）',
  `description`   MEDIUMTEXT   NULL COMMENT '商品描述',
  `spec_type`     TINYINT      NOT NULL DEFAULT 0 COMMENT '0无规格 1单维 2二维',
  `spec_options`  VARCHAR(255) NOT NULL DEFAULT '' COMMENT '规格项，JSON 数组',
  `status`        TINYINT      NOT NULL DEFAULT 0 COMMENT '0下架 1上架',
  `sold_out_hidden` TINYINT    NOT NULL DEFAULT 1 COMMENT '1售罄后列表隐藏',
  `sort`          INT          NOT NULL DEFAULT 0,
  `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`       TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_product_listing` (`status`, `deleted`, `sort`, `created_at`),
  KEY `idx_product_category` (`category_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品';

-- ------------------------------------------------------------
-- SKU / 库存 / 流水 / 购物车
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `product_sku`;
CREATE TABLE `product_sku` (
                               `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                               `product_id` BIGINT UNSIGNED NOT NULL,
                               `spec_text`  VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '规格文本，单规格为空串',
                               `price`      DECIMAL(10,2) NOT NULL COMMENT 'SKU 售价',
                               `code`       VARCHAR(64)  NOT NULL DEFAULT '' COMMENT 'SKU 编码，可空',
                               `status`     TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
                               `sort`       INT          NOT NULL DEFAULT 0,
                               `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               `updated_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                               PRIMARY KEY (`id`),
                               UNIQUE KEY `uk_sku_product_spec` (`product_id`, `spec_text`),
                               KEY `idx_sku_product` (`product_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品SKU';

-- ------------------------------------------------------------
-- 订单（收货信息为快照；金额单位元，服务端以分计算后落库）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `orders`;
CREATE TABLE `orders` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `order_no`         VARCHAR(32)  NOT NULL COMMENT '订单号，可用于转账备注核对',
  `user_id`          BIGINT UNSIGNED NOT NULL,
  `status`           TINYINT      NOT NULL DEFAULT 0 COMMENT '0待付款 1待确认收款 2待发货 3已发货 4已完成 5已取消',
  `goods_amount`     DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '商品小计',
  `freight_amount`   DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '运费',
  `pay_amount`       DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '应付合计',
  `receiver_name`    VARCHAR(20)  NOT NULL,
  `receiver_phone`   VARCHAR(20)  NOT NULL,
  `receiver_province` VARCHAR(32) NOT NULL DEFAULT '',
  `receiver_city`    VARCHAR(32)  NOT NULL DEFAULT '',
  `receiver_district` VARCHAR(32) NOT NULL DEFAULT '',
  `receiver_detail`  VARCHAR(120) NOT NULL,
  `remark`           VARCHAR(100) NOT NULL DEFAULT '' COMMENT '用户备注',
  `admin_remark`     VARCHAR(255) NOT NULL DEFAULT '' COMMENT '后台备注，仅店主可见',
  `pay_method`       VARCHAR(16)  NOT NULL DEFAULT 'OFFLINE' COMMENT 'OFFLINE线下 / WECHAT / ALIPAY（预留）',
  `proof_url`        VARCHAR(255) NOT NULL DEFAULT '' COMMENT '付款凭证图片',
  `proof_uploaded_at` DATETIME    NULL,
  `proof_reject_reason` VARCHAR(100) NOT NULL DEFAULT '',
  `tracking_company` VARCHAR(32)  NOT NULL DEFAULT '',
  `tracking_no`      VARCHAR(32)  NOT NULL DEFAULT '',
  `pay_expire_at`    DATETIME     NOT NULL COMMENT '支付截止时间',
  `paid_at`          DATETIME     NULL COMMENT '管理员确认收款时间',
  `shipped_at`       DATETIME     NULL,
  `completed_at`     DATETIME     NULL,
  `cancelled_at`     DATETIME     NULL,
  `cancel_reason`    VARCHAR(100) NOT NULL DEFAULT '',
  `cancel_requested_at` DATETIME NULL COMMENT '用户提交取消申请时间',
  `cancel_request_reason` VARCHAR(100) NOT NULL DEFAULT '' COMMENT '用户取消申请原因',
  `created_at`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`          TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  KEY `idx_order_user` (`user_id`, `status`, `created_at`),
  KEY `idx_order_status` (`status`, `created_at`),
  KEY `idx_order_phone` (`receiver_phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单';

-- ------------------------------------------------------------
-- 订单明细（商品快照）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `order_items`;
CREATE TABLE `order_items` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `order_id`      BIGINT UNSIGNED NOT NULL,
  `product_id`    BIGINT UNSIGNED NOT NULL,
  `sku_id`        BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'SKU ID',
  `product_name`  VARCHAR(60)  NOT NULL COMMENT '下单时名称快照',
  `product_image` VARCHAR(255) NOT NULL DEFAULT '' COMMENT '下单时主图快照',
  `spec_text`     VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '规格快照，如 红色/L',
  `price`         DECIMAL(10,2) NOT NULL COMMENT '下单时单价',
  `quantity`      INT          NOT NULL,
  `subtotal`      DECIMAL(10,2) NOT NULL COMMENT 'price * quantity',
  `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_item_order` (`order_id`),
  KEY `idx_item_product` (`product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单明细';

-- ------------------------------------------------------------
-- 店铺设置（单行，id 固定为 1）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `shop_settings`;
CREATE TABLE `shop_settings` (
  `id`                   TINYINT UNSIGNED NOT NULL DEFAULT 1,
  `shop_name`            VARCHAR(64)  NOT NULL DEFAULT '极简商城',
  `freight_type`         TINYINT      NOT NULL DEFAULT 0 COMMENT '0全店包邮 1固定运费 2满额包邮',
  `freight_fixed`        DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '固定运费',
  `freight_free_threshold` DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '满额包邮门槛',
  `wechat_qr`            VARCHAR(255) NOT NULL DEFAULT '' COMMENT '微信收款码图片',
  `alipay_qr`            VARCHAR(255) NOT NULL DEFAULT '' COMMENT '支付宝收款码图片',
  `pay_account_text`     VARCHAR(255) NOT NULL DEFAULT '' COMMENT '收款账号文字说明',
  `service_contact`      VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '客服联系方式',
  `pay_timeout_minutes`  INT          NOT NULL DEFAULT 30 COMMENT '支付超时分钟数',
  `auto_complete_days`   INT          NOT NULL DEFAULT 10 COMMENT '发货后自动确认收货天数',
  `updated_at`           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='店铺设置';




DROP TABLE IF EXISTS `inventories`;
CREATE TABLE `inventories` (
                               `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                               `product_id`   BIGINT UNSIGNED NOT NULL,
                               `sku_id`       BIGINT UNSIGNED NOT NULL,
                               `stock`        INT NOT NULL DEFAULT 0 COMMENT '可售库存',
                               `locked_stock` INT NOT NULL DEFAULT 0 COMMENT '锁定库存（预留）',
                               `version`      INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
                               `created_at`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               `updated_at`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                               PRIMARY KEY (`id`),
                               UNIQUE KEY `uk_inventory_sku` (`sku_id`),
                               KEY `idx_inventory_product` (`product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='SKU库存';

DROP TABLE IF EXISTS `inventory_logs`;
CREATE TABLE `inventory_logs` (
                                  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                                  `product_id`   BIGINT UNSIGNED NOT NULL,
                                  `sku_id`       BIGINT UNSIGNED NOT NULL,
                                  `type`         TINYINT NOT NULL COMMENT '1期初 2入库 3下单扣减 4取消返还 5盘点调整 6后台修正',
                                  `change_qty`   INT NOT NULL COMMENT '变动数量，扣减为负',
                                  `before_stock` INT NOT NULL,
                                  `after_stock`  INT NOT NULL,
                                  `biz_type`     VARCHAR(32) NOT NULL DEFAULT '' COMMENT '业务类型 ORDER/MANUAL/INIT',
                                  `biz_no`       VARCHAR(64) NOT NULL DEFAULT '' COMMENT '业务单号',
                                  `operator`     VARCHAR(32) NOT NULL DEFAULT '' COMMENT '操作人',
                                  `remark`       VARCHAR(200) NOT NULL DEFAULT '',
                                  `created_at`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                  PRIMARY KEY (`id`),
                                  UNIQUE KEY `uk_inventory_log_biz` (`biz_type`, `biz_no`, `sku_id`, `type`),
                                  KEY `idx_inventory_log_sku` (`sku_id`, `created_at`),
                                  KEY `idx_inventory_log_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库存流水';

DROP TABLE IF EXISTS `cart_items`;
CREATE TABLE `cart_items` (
                              `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                              `user_id`    BIGINT UNSIGNED NOT NULL,
                              `product_id` BIGINT UNSIGNED NOT NULL,
                              `sku_id`     BIGINT UNSIGNED NOT NULL,
                              `quantity`   INT NOT NULL DEFAULT 1,
                              `checked`    TINYINT NOT NULL DEFAULT 1 COMMENT '1选中 0未选中',
                              `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                              `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                              PRIMARY KEY (`id`),
                              UNIQUE KEY `uk_cart_user_sku` (`user_id`, `sku_id`),
                              KEY `idx_cart_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='购物车';

-- ------------------------------------------------------------
-- 后台角色与菜单权限
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `roles`;
CREATE TABLE `roles` (
                         `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                         `name`       VARCHAR(32) NOT NULL,
                         `code`       VARCHAR(32) NOT NULL COMMENT '角色编码，SUPER_ADMIN 为内置超管',
                         `status`     TINYINT NOT NULL DEFAULT 1,
                         `remark`     VARCHAR(200) NOT NULL DEFAULT '',
                         `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                         `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                         `deleted`    TINYINT NOT NULL DEFAULT 0,
                         PRIMARY KEY (`id`),
                         UNIQUE KEY `uk_role_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='后台角色';

DROP TABLE IF EXISTS `menus`;
CREATE TABLE `menus` (
                         `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                         `parent_id`  BIGINT UNSIGNED NOT NULL DEFAULT 0,
                         `name`       VARCHAR(32) NOT NULL,
                         `type`       VARCHAR(16) NOT NULL DEFAULT 'MENU' COMMENT 'DIR/MENU/BUTTON',
                         `path`       VARCHAR(100) NOT NULL DEFAULT '',
                         `component`  VARCHAR(100) NOT NULL DEFAULT '',
                         `permission` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '接口权限码',
                         `icon`       VARCHAR(32) NOT NULL DEFAULT '',
                         `sort`       INT NOT NULL DEFAULT 0,
                         `status`     TINYINT NOT NULL DEFAULT 1,
                         `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                         `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                         PRIMARY KEY (`id`),
                         KEY `idx_menu_parent` (`parent_id`, `sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='后台菜单与权限点';

DROP TABLE IF EXISTS `admin_roles`;
CREATE TABLE `admin_roles` (
                               `id`       BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                               `admin_id` BIGINT UNSIGNED NOT NULL,
                               `role_id`  BIGINT UNSIGNED NOT NULL,
                               PRIMARY KEY (`id`),
                               UNIQUE KEY `uk_admin_role` (`admin_id`, `role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='管理员角色';

DROP TABLE IF EXISTS `role_menus`;
CREATE TABLE `role_menus` (
                              `id`      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                              `role_id` BIGINT UNSIGNED NOT NULL,
                              `menu_id` BIGINT UNSIGNED NOT NULL,
                              PRIMARY KEY (`id`),
                              UNIQUE KEY `uk_role_menu` (`role_id`, `menu_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色菜单权限';

-- ------------------------------------------------------------
-- 页面访问日志
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `access_logs`;
CREATE TABLE `access_logs` (
                               `id`              BIGINT       NOT NULL AUTO_INCREMENT,
                               `source`          VARCHAR(16)  NOT NULL COMMENT '来源：FRONTEND 前台 / ADMIN 后台',
                               `log_type`        VARCHAR(16)  NOT NULL DEFAULT 'PAGE' COMMENT '类型：PAGE 页面 / API 接口',
                               `page_path`       VARCHAR(200) NOT NULL DEFAULT '' COMMENT '页面路径 / 接口路径',
                               `page_title`      VARCHAR(100) NOT NULL DEFAULT '' COMMENT '页面标题 / 接口标题',
                               `request_method`  VARCHAR(10)  NOT NULL DEFAULT '' COMMENT '接口请求方法',
                               `request_params`  TEXT         NULL COMMENT '接口入参（查询参数 + 请求体）',
                               `response_body`   MEDIUMTEXT   NULL COMMENT '接口出参（响应体）',
                               `http_status`     INT          NULL COMMENT 'HTTP 状态码',
                               `duration_ms`     INT          NULL COMMENT '接口耗时（毫秒）',
                               `user_id`         BIGINT       NULL COMMENT '前台用户 ID',
                               `admin_id`        BIGINT       NULL COMMENT '后台管理员 ID',
                               `ip`              VARCHAR(64)  NOT NULL DEFAULT '',
                               `user_agent`      VARCHAR(500) NOT NULL DEFAULT '',
                               `referer`         VARCHAR(500) NOT NULL DEFAULT '',
                               `created_at`      DATETIME     NOT NULL COMMENT '访问时间',
                               PRIMARY KEY (`id`),
                               KEY `idx_source_created` (`source`, `created_at`),
                               KEY `idx_type_created` (`log_type`, `created_at`),
                               KEY `idx_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='访问日志（页面 + 接口）';

-- ------------------------------------------------------------
-- 定时任务分布式锁（ShedLock）
-- 多实例部署时保证同一时刻只有一个实例执行同一任务
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `shedlock`;
CREATE TABLE `shedlock` (
  `name`       VARCHAR(64)  NOT NULL COMMENT '任务名',
  `lock_until` TIMESTAMP(3) NOT NULL COMMENT '锁释放时间',
  `locked_at`  TIMESTAMP(3) NOT NULL COMMENT '加锁时间',
  `locked_by`  VARCHAR(255) NOT NULL COMMENT '持有锁的实例',
  PRIMARY KEY (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='定时任务分布式锁';

-- ============================================================
-- 初始化数据
-- 管理员账号由后端启动时创建（admin / admin123，BCrypt 加密），
-- 避免在 SQL 中硬编码密文。
-- ============================================================
INSERT INTO `shop_settings`
  (`id`, `shop_name`, `freight_type`, `freight_fixed`, `freight_free_threshold`,
   `pay_account_text`, `service_contact`, `pay_timeout_minutes`, `auto_complete_days`)
VALUES
  (1, '极简商城', 0, 0.00, 0.00, '请转账时在备注中填写订单号后 6 位', '微信：simple_shop_kf', 30, 10);

INSERT INTO `categories` (`id`, `parent_id`, `level`, `path`, `name`, `sort`, `show_in_nav`, `status`) VALUES
  (2, 0, 1, '/2/', '示例分类', 1, 1, 1);

INSERT INTO `products`
  (`category_id`, `name`, `cover_image`, `images`, `price`, `sales`,
   `description`, `spec_type`, `spec_options`, `status`, `sold_out_hidden`, `sort`)
VALUES
  (2, '示例商品 · 标准款', '', '[]', 99.00, 0,
   '这是初始化示例商品，请在后台修改图片、价格与库存后再上架销售。', 0, '[]', 1, 1, 0);

INSERT INTO `product_sku` (`product_id`, `spec_text`, `price`, `status`, `sort`)
SELECT `id`, '', `price`, 1, 0 FROM `products`;

INSERT INTO `inventories` (`product_id`, `sku_id`, `stock`)
SELECT p.`id`, s.`id`, 100
FROM `products` p JOIN `product_sku` s ON s.`product_id` = p.`id`;

INSERT INTO `inventory_logs`
  (`product_id`, `sku_id`, `type`, `change_qty`, `before_stock`, `after_stock`, `biz_type`, `biz_no`, `operator`, `remark`)
SELECT `product_id`, `sku_id`, 1, `stock`, 0, `stock`, 'INIT', CONCAT('INIT-', `sku_id`), 'SYSTEM', '初始化库存'
FROM `inventories`;

INSERT INTO `roles` (`id`, `name`, `code`, `status`, `remark`) VALUES
  (1, '超级管理员', 'SUPER_ADMIN', 1, '内置角色，拥有全部权限，不可删除'),
  (2, '店长', 'SHOP_MANAGER', 1, '运营级角色，可管理商品/订单/用户/库存等；不可管理账号/角色/菜单');

INSERT INTO `menus` (`id`, `parent_id`, `name`, `type`, `path`, `component`, `permission`, `icon`, `sort`, `status`) VALUES
  (1, 0, '商品管理', 'MENU', '/products', 'Products', 'product', 'Goods', 1, 1),
  (2, 0, '分类管理', 'MENU', '/categories', 'Categories', 'category', 'Menu', 2, 1),
  (3, 0, '订单管理', 'MENU', '/orders', 'Orders', 'order', 'Tickets', 3, 1),
  (4, 0, '用户管理', 'MENU', '/users', 'Users', 'user', 'User', 4, 1),
  (5, 0, '库存管理', 'MENU', '/inventories', 'Inventories', 'inventory', 'Box', 5, 1),
  (6, 0, '店铺设置', 'MENU', '/settings', 'Settings', 'setting', 'Setting', 6, 1),
  (7, 0, '访问日志', 'MENU', '/access-logs', 'AccessLogs', 'log', 'Document', 7, 1),
  (8, 0, '账号管理', 'MENU', '/admins', 'Admins', 'admin', 'Avatar', 8, 1),
  (9, 0, '角色权限', 'MENU', '/roles', 'Roles', 'role', 'Key', 9, 1),
  (10, 0, '菜单维护', 'MENU', '/menus', 'Menus', 'role', 'Operation', 10, 1);

-- 超管拥有全部 10 个菜单
INSERT INTO `role_menus` (`role_id`, `menu_id`)
SELECT 1, `id` FROM `menus`;

-- 店长拥有 1-7 号菜单（商品/分类/订单/用户/库存/店铺设置/访问日志），排除 账号/角色/菜单
INSERT INTO `role_menus` (`role_id`, `menu_id`) VALUES
  (2, 1), (2, 2), (2, 3), (2, 4), (2, 5), (2, 6), (2, 7);


SET FOREIGN_KEY_CHECKS = 1;
