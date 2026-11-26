-- ------------------------------------------------------------
-- 迁移脚本：补充 SHOP_MANAGER（店长）角色及菜单权限
-- ------------------------------------------------------------
-- 适用场景：在引入 SHOP_MANAGER 角色之前已部署的数据库（仅有 SUPER_ADMIN）。
-- 执行方式：在 simple_shop 数据库中执行一次，脚本幂等，可重复执行。
-- 执行后：超管登录后台 → 账号管理 → 新增管理员，创建 shop 账号并分配「店长」角色。
-- ------------------------------------------------------------

INSERT INTO `roles` (`id`, `name`, `code`, `status`, `remark`)
VALUES (2, '店长', 'SHOP_MANAGER', 1, '运营级角色，可管理商品/订单/用户/库存等；不可管理账号/角色/菜单')
ON DUPLICATE KEY UPDATE
  `name`   = VALUES(`name`),
  `code`   = VALUES(`code`),
  `status` = VALUES(`status`),
  `remark` = VALUES(`remark`);

-- 店长菜单权限：商品/分类/订单/用户/库存/店铺设置/访问日志（menu_id 1-7）
-- 排除：账号管理(8)、角色权限(9)、菜单维护(10)
INSERT IGNORE INTO `role_menus` (`role_id`, `menu_id`) VALUES
  (2, 1), (2, 2), (2, 3), (2, 4), (2, 5), (2, 6), (2, 7);
