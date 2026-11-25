-- ============================================================
-- 极简商城 PRD v1.1 迁移脚本（一次性执行）
-- 执行方式（需 root / DDL 权限）：
--   mysql -uroot -p < sql/migration_v1_1.sql
-- 执行前请先备份数据库：
--   mysqldump -uroot -p simple_shop > backup_before_v1_1.sql
-- 说明：
--   1. 分类升级为三级树，并增加前台展示开关；
--   2. 库存从 products.stock 迁移到 SKU + inventories，并写期初流水；
--   3. 新增购物车、角色菜单权限表；
--   4. 存量商品按规格项拆分 SKU，库存均分，余数给第一条 SKU。
-- ============================================================
USE `simple_shop`;
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ------------------------------------------------------------
-- 1. 分类树
-- ------------------------------------------------------------
ALTER TABLE `categories`
  ADD COLUMN `parent_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '父级ID，0为根' AFTER `id`,
  ADD COLUMN `level` TINYINT NOT NULL DEFAULT 1 COMMENT '层级 1-3' AFTER `parent_id`,
  ADD COLUMN `path` VARCHAR(255) NOT NULL DEFAULT '/' COMMENT '路径，如 /1/4/9/' AFTER `level`,
  ADD COLUMN `show_in_nav` TINYINT NOT NULL DEFAULT 0 COMMENT '1前台导航展示 0仅后台' AFTER `sort`,
  ADD KEY `idx_category_parent` (`parent_id`, `sort`);

UPDATE `categories`
SET `parent_id` = 0,
    `level` = 1,
    `path` = CONCAT('/', `id`, '/'),
    `show_in_nav` = 1
WHERE `deleted` = 0;

-- ------------------------------------------------------------
-- 2. 商品库存字段与订单明细 SKU
-- ------------------------------------------------------------
ALTER TABLE `products`
  ADD COLUMN `total_stock` INT NOT NULL DEFAULT 0 COMMENT 'SKU库存汇总，仅供列表展示' AFTER `price`;

ALTER TABLE `order_items`
  ADD COLUMN `sku_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'SKU ID' AFTER `product_id`;

-- ------------------------------------------------------------
-- 3. SKU / 库存 / 流水 / 购物车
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
-- 4. 角色与菜单权限
-- ------------------------------------------------------------
ALTER TABLE `admins`
  ADD COLUMN `status` TINYINT NOT NULL DEFAULT 1 COMMENT '1正常 0禁用' AFTER `name`;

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
-- 5. 存量商品生成 SKU（按规格项拆分，库存均分）
-- ------------------------------------------------------------
INSERT INTO `product_sku` (`product_id`, `spec_text`, `price`, `status`, `sort`)
SELECT p.`id`, jt.`opt`, p.`price`, 1, jt.`idx`
FROM `products` p
JOIN JSON_TABLE(
        CAST(CASE WHEN JSON_VALID(p.`spec_options`) THEN p.`spec_options` ELSE '[]' END AS JSON),
        '$[*]' COLUMNS (`idx` FOR ORDINALITY, `opt` VARCHAR(64) PATH '$')
     ) jt
WHERE p.`deleted` = 0 AND p.`spec_type` <> 0 AND JSON_LENGTH(p.`spec_options`) > 0;

-- 没有规格项的商品生成默认 SKU
INSERT INTO `product_sku` (`product_id`, `spec_text`, `price`, `status`, `sort`)
SELECT p.`id`, '', p.`price`, 1, 0
FROM `products` p
WHERE p.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `product_sku` s WHERE s.`product_id` = p.`id`);

-- 按 SKU 数量均分库存，余数给第一条
INSERT INTO `inventories` (`product_id`, `sku_id`, `stock`)
SELECT s.`product_id`, s.`id`,
       CASE WHEN s.`sort` = m.`min_sort`
            THEN p.`stock` - FLOOR(p.`stock` / c.`cnt`) * (c.`cnt` - 1)
            ELSE FLOOR(p.`stock` / c.`cnt`) END
FROM `product_sku` s
JOIN `products` p ON p.`id` = s.`product_id`
JOIN (SELECT `product_id`, MIN(`sort`) AS `min_sort` FROM `product_sku` GROUP BY `product_id`) m
     ON m.`product_id` = s.`product_id`
JOIN (SELECT `product_id`, COUNT(*) AS `cnt` FROM `product_sku` GROUP BY `product_id`) c
     ON c.`product_id` = s.`product_id`;

-- 期初流水
INSERT INTO `inventory_logs`
  (`product_id`, `sku_id`, `type`, `change_qty`, `before_stock`, `after_stock`, `biz_type`, `biz_no`, `operator`, `remark`)
SELECT `product_id`, `sku_id`, 1, `stock`, 0, `stock`, 'INIT', CONCAT('INIT-', `sku_id`), 'SYSTEM', 'v1.1 存量迁移'
FROM `inventories`;

-- 商品汇总库存与展示价
UPDATE `products` p
SET p.`total_stock` = (SELECT COALESCE(SUM(i.`stock`), 0) FROM `inventories` i WHERE i.`product_id` = p.`id`),
    p.`price` = (SELECT MIN(s.`price`) FROM `product_sku` s WHERE s.`product_id` = p.`id`);

-- 回填历史订单明细 SKU
UPDATE `order_items` oi
JOIN `product_sku` s ON s.`product_id` = oi.`product_id` AND s.`spec_text` = oi.`spec_text`
SET oi.`sku_id` = s.`id`
WHERE oi.`sku_id` = 0;

UPDATE `order_items` oi
JOIN `product_sku` s ON s.`product_id` = oi.`product_id` AND s.`spec_text` = ''
SET oi.`sku_id` = s.`id`
WHERE oi.`sku_id` = 0;

-- 删除旧的商品库存列（库存已由 inventories 维护）
ALTER TABLE `products` DROP COLUMN `stock`;

-- ------------------------------------------------------------
-- 6. 内置角色与菜单权限
-- ------------------------------------------------------------
INSERT INTO `roles` (`id`, `name`, `code`, `status`, `remark`) VALUES
  (1, '超级管理员', 'SUPER_ADMIN', 1, '内置角色，拥有全部权限，不可删除');

INSERT INTO `menus` (`id`, `parent_id`, `name`, `type`, `path`, `component`, `permission`, `sort`, `status`) VALUES
  (1, 0, '商品管理', 'MENU', '/products', 'Products', 'product', 1, 1),
  (2, 0, '分类管理', 'MENU', '/categories', 'Categories', 'category', 2, 1),
  (3, 0, '订单管理', 'MENU', '/orders', 'Orders', 'order', 3, 1),
  (4, 0, '用户管理', 'MENU', '/users', 'Users', 'user', 4, 1),
  (5, 0, '库存管理', 'MENU', '/inventories', 'Inventories', 'inventory', 5, 1),
  (6, 0, '店铺设置', 'MENU', '/settings', 'Settings', 'setting', 6, 1),
  (7, 0, '访问日志', 'MENU', '/access-logs', 'AccessLogs', 'log', 7, 1),
  (8, 0, '账号管理', 'MENU', '/admins', 'Admins', 'admin', 8, 1),
  (9, 0, '角色权限', 'MENU', '/roles', 'Roles', 'role', 9, 1);

INSERT INTO `role_menus` (`role_id`, `menu_id`)
SELECT 1, `id` FROM `menus`;

INSERT INTO `admin_roles` (`admin_id`, `role_id`)
SELECT `id`, 1 FROM `admins`;

SET FOREIGN_KEY_CHECKS = 1;

-- 校验：商品汇总库存应等于 SKU 库存之和
-- SELECT p.id, p.total_stock, SUM(i.stock) AS sku_stock
-- FROM products p JOIN inventories i ON i.product_id = p.id
-- GROUP BY p.id HAVING p.total_stock <> sku_stock;
