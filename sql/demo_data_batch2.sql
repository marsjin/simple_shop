-- 第二批演示数据（增量写入，不影响第一批与真实订单）
USE `simple_shop`;
SET NAMES utf8mb4;

DELETE FROM `order_items` WHERE order_id BETWEEN 4007 AND 4099;
DELETE FROM `orders` WHERE id BETWEEN 4007 AND 4099;
DELETE FROM `user_addresses` WHERE id BETWEEN 5004 AND 5099;
DELETE FROM `users` WHERE id BETWEEN 3004 AND 3099;
DELETE FROM `product_sku` WHERE product_id BETWEEN 1011 AND 1099;
DELETE FROM `inventories` WHERE product_id BETWEEN 1011 AND 1099;
DELETE FROM `inventory_logs` WHERE product_id BETWEEN 1011 AND 1099;
DELETE FROM `products` WHERE id BETWEEN 1011 AND 1099;
-- 分类树（含 2005/2006 及二、三级末级）统一由 demo_data.sql 维护，本批不再变动分类

INSERT INTO `products` (`id`,`category_id`,`name`,`cover_image`,`images`,`price`,`total_stock`,`sales`,`description`,`spec_type`,`spec_options`,`status`,`sold_out_hidden`,`sort`,`created_at`) VALUES
  (1011, 2202, '冷萃咖啡液 6 瓶装', '/uploads/demo/1011.jpg', '["/uploads/demo/1011.jpg"]', 99.00, 72, 54, '低温慢萃 16 小时，兑水或牛奶即可，冷藏可保存 14 天。
每瓶 30ml，建议兑 200ml 水或奶。
开封后请冷藏并在 24 小时内饮用。', 1, '["无糖","微糖"]', 1, 1, 4, '2026-10-20 10:00:00'),
  (1012, 2204, '手冲电子秤（带计时）', '/uploads/demo/1012.jpg', '["/uploads/demo/1012.jpg"]', 129.00, 29, 41, '0.1g 精度，自带计时与注水提醒，最大承重 3kg。
Type-C 充电，满电可用约 30 小时。
硅胶垫可拆卸清洗，适合日常手冲。', 0, '[]', 1, 1, 5, '2026-10-21 10:00:00'),
  (1013, 2214, '白牡丹白茶茶包礼盒', '/uploads/demo/1013.jpg', '["/uploads/demo/1013.jpg"]', 88.00, 64, 73, '福建福鼎白牡丹，独立三角茶包，冷泡热泡都合适。
礼盒装附冲泡说明卡，适合送人。
建议 90℃ 水温冲泡 2 分钟，可续水 3 次。', 1, '["12 包","24 包"]', 1, 1, 1, '2026-10-22 10:00:00'),
  (1014, 2215, '白瓷盖碗 150ml', '/uploads/demo/1014.jpg', '["/uploads/demo/1014.jpg"]', 139.00, 21, 35, '高温白瓷，碗沿外翻不烫手，出汤顺畅。
容量 150ml，适合单人功夫茶。
手工修坯，尺寸略有差异属正常。', 1, '["月白","青灰"]', 1, 1, 2, '2026-10-23 10:00:00'),
  (1015, 2216, '冬日咖啡礼盒（豆+杯+卡）', '/uploads/demo/1015.jpg', '["/uploads/demo/1015.jpg"]', 168.00, 16, 29, '内含 250g 咖啡豆、陶瓷马克杯与手写贺卡，可直接送礼。
礼盒为可回收牛皮纸材质，附手提绳。
可备注贺卡内容，未备注则默认空白。', 1, '["中度烘焙","深度烘焙"]', 1, 1, 1, '2026-10-24 10:00:00'),
  (1016, 2207, '香薰扩香石套装', '/uploads/demo/1016.jpg', '["/uploads/demo/1016.jpg"]', 79.00, 83, 66, '天然石膏扩香石，滴入精油后可留香 3-5 天。
套装含扩香石 2 枚与 10ml 精油 1 瓶。
避免阳光直射，勿用水冲洗。', 1, '["雪松","白茶"]', 1, 1, 3, '2026-10-25 10:00:00'),
  (1017, 2209, '折叠露营杯 300ml', '/uploads/demo/1017.jpg', '["/uploads/demo/1017.jpg"]', 59.00, 95, 112, '食品级硅胶折叠杯，收起后仅 3cm 高，适合露营与出差。
耐温 -20℃ 至 120℃，可装热水。
附挂扣，可挂在背包外侧。', 1, '["沙色","军绿"]', 1, 1, 3, '2026-10-26 10:00:00'),
  (1018, 2211, '牛皮纸手账本 A5', '/uploads/demo/1018.jpg', '["/uploads/demo/1018.jpg"]', 36.00, 150, 134, '100g 米白道林纸，180° 平摊不硌手，钢笔书写不洇墨。
A5 尺寸 96 页，附书签带与松紧绑带。
封皮为可回收牛皮纸，可自行贴纸装饰。', 1, '["方格","横线","空白"]', 1, 1, 4, '2026-10-27 10:00:00');

INSERT INTO `users` (`id`,`phone`,`nickname`,`status`,`last_login_at`,`created_at`) VALUES
  (3004, '13600004444', '苏念', 1, '2026-11-10 10:22:00', '2026-10-20 09:00:00'),
  (3005, '13500005555', '何川', 1, '2026-11-12 19:40:00', '2026-10-20 09:00:00'),
  (3006, '13400006666', '方糖', 1, '2026-11-15 08:55:00', '2026-10-20 09:00:00'),
  (3007, '13300007777', '沈知白', 1, '2026-11-19 21:10:00', '2026-10-20 09:00:00'),
  (3008, '13200008888', '许一', 1, '2026-11-22 14:26:00', '2026-10-20 09:00:00');

INSERT INTO `user_addresses` (`id`,`user_id`,`receiver_name`,`receiver_phone`,`province`,`city`,`district`,`detail`,`is_default`) VALUES
  (5004, 3004, '苏念', '13600004444', '江苏省', '南京市', '鼓楼区', '中山北路 101 号 2 单元 602', 1),
  (5005, 3005, '何川', '13500005555', '四川省', '成都市', '武侯区', '天府大道中段 666 号 18 楼', 1),
  (5006, 3006, '方糖', '13400006666', '北京市', '北京市', '朝阳区', '望京西路 48 号院 6 号楼 901', 1),
  (5007, 3007, '沈知白', '13300007777', '浙江省', '宁波市', '鄞州区', '南部商务区水街 5 号 1203', 1),
  (5008, 3008, '许一', '13200008888', '福建省', '厦门市', '思明区', '环岛东路 1699 号 3 栋 501', 1);

INSERT INTO `orders` (`id`,`order_no`,`user_id`,`status`,`goods_amount`,`freight_amount`,`pay_amount`,`receiver_name`,`receiver_phone`,`receiver_province`,`receiver_city`,`receiver_district`,`receiver_detail`,`remark`,`admin_remark`,`pay_method`,`proof_url`,`proof_uploaded_at`,`tracking_company`,`tracking_no`,`pay_expire_at`,`paid_at`,`shipped_at`,`completed_at`,`cancelled_at`,`cancel_reason`,`created_at`) VALUES
  (4007, '202610280007', 3004, 4, 147.00, 0.00, 147.00, '苏念', '13600004444', '江苏省', '南京市', '鼓楼区', '中山北路 101 号 2 单元 602', '', '', 'OFFLINE', '', NULL, '中通快递', 'ZT7788991001', DATE_ADD('2026-10-28 15:20:00', INTERVAL 30 MINUTE), '2026-10-28 15:33:00', '2026-10-29 11:00:00', '2026-10-31 18:40:00', NULL, '', '2026-10-28 15:20:00'),
  (4008, '202611020008', 3005, 4, 168.00, 0.00, 168.00, '何川', '13500005555', '四川省', '成都市', '武侯区', '天府大道中段 666 号 18 楼', '请写生日贺卡：天天开心', '', 'OFFLINE', '', NULL, '顺丰速运', 'SF1403278902', DATE_ADD('2026-11-02 09:05:00', INTERVAL 30 MINUTE), '2026-11-02 09:18:00', '2026-11-02 16:30:00', '2026-11-05 12:10:00', NULL, '', '2026-11-02 09:05:00'),
  (4009, '202611080009', 3006, 4, 234.00, 0.00, 234.00, '方糖', '13400006666', '北京市', '北京市', '朝阳区', '望京西路 48 号院 6 号楼 901', '', '', 'OFFLINE', '', NULL, '圆通速递', 'YT5566778899', DATE_ADD('2026-11-08 20:14:00', INTERVAL 30 MINUTE), '2026-11-08 20:26:00', '2026-11-09 10:05:00', '2026-11-12 09:30:00', NULL, '', '2026-11-08 20:14:00'),
  (4010, '202611120010', 3007, 4, 139.00, 0.00, 139.00, '沈知白', '13300007777', '浙江省', '宁波市', '鄞州区', '南部商务区水街 5 号 1203', '易碎品请轻放', '', 'OFFLINE', '', NULL, '顺丰速运', 'SF1403278915', DATE_ADD('2026-11-12 13:48:00', INTERVAL 30 MINUTE), '2026-11-12 14:00:00', '2026-11-13 09:40:00', '2026-11-15 16:20:00', NULL, '', '2026-11-12 13:48:00'),
  (4011, '202611160011', 3008, 4, 129.00, 0.00, 129.00, '许一', '13200008888', '福建省', '厦门市', '思明区', '环岛东路 1699 号 3 栋 501', '', '', 'OFFLINE', '', NULL, '京东物流', 'JD0099887766', DATE_ADD('2026-11-16 11:32:00', INTERVAL 30 MINUTE), '2026-11-16 11:45:00', '2026-11-17 14:10:00', '2026-11-19 10:00:00', NULL, '', '2026-11-16 11:32:00'),
  (4012, '202611200012', 3004, 3, 79.00, 8.00, 87.00, '苏念', '13600004444', '江苏省', '南京市', '鼓楼区', '中山北路 101 号 2 单元 602', '', '', 'OFFLINE', '', NULL, '中通快递', 'ZT7788991012', DATE_ADD('2026-11-20 09:26:00', INTERVAL 30 MINUTE), '2026-11-20 09:40:00', '2026-11-22 10:15:00', NULL, NULL, '', '2026-11-20 09:26:00'),
  (4013, '202611220013', 3005, 3, 176.00, 0.00, 176.00, '何川', '13500005555', '四川省', '成都市', '武侯区', '天府大道中段 666 号 18 楼', '', '', 'OFFLINE', '', NULL, '顺丰速运', 'SF1403278928', DATE_ADD('2026-11-22 18:02:00', INTERVAL 30 MINUTE), '2026-11-22 18:15:00', '2026-11-23 11:20:00', NULL, NULL, '', '2026-11-22 18:02:00'),
  (4014, '202611240014', 3006, 3, 177.00, 0.00, 177.00, '方糖', '13400006666', '北京市', '北京市', '朝阳区', '望京西路 48 号院 6 号楼 901', '', '', 'OFFLINE', '', NULL, '韵达快递', 'YD3322110099', DATE_ADD('2026-11-24 10:44:00', INTERVAL 30 MINUTE), '2026-11-24 10:58:00', '2026-11-25 09:05:00', NULL, NULL, '', '2026-11-24 10:44:00'),
  (4015, '202611240015', 3007, 2, 168.00, 0.00, 168.00, '沈知白', '13300007777', '浙江省', '宁波市', '鄞州区', '南部商务区水街 5 号 1203', '贺卡写：新年快乐', '', 'OFFLINE', '', NULL, '', '', DATE_ADD('2026-11-24 20:18:00', INTERVAL 30 MINUTE), '2026-11-24 20:30:00', NULL, NULL, NULL, '', '2026-11-24 20:18:00'),
  (4016, '202611250016', 3008, 2, 72.00, 8.00, 80.00, '许一', '13200008888', '福建省', '厦门市', '思明区', '环岛东路 1699 号 3 栋 501', '', '', 'OFFLINE', '', NULL, '', '', DATE_ADD('2026-11-25 10:08:00', INTERVAL 30 MINUTE), '2026-11-25 10:20:00', NULL, NULL, NULL, '', '2026-11-25 10:08:00'),
  (4017, '202611250017', 3004, 1, 228.00, 0.00, 228.00, '苏念', '13600004444', '江苏省', '南京市', '鼓楼区', '中山北路 101 号 2 单元 602', '支付宝转账，备注后 6 位 250017', '', 'OFFLINE', '', '2026-11-25 14:40:00', '', '', DATE_ADD('2026-11-25 14:22:00', INTERVAL 30 MINUTE), NULL, NULL, NULL, NULL, '', '2026-11-25 14:22:00'),
  (4018, '202611250018', 3005, 0, 139.00, 0.00, 139.00, '何川', '13500005555', '四川省', '成都市', '武侯区', '天府大道中段 666 号 18 楼', '', '', 'OFFLINE', '', NULL, '', '', DATE_ADD(NOW(), INTERVAL 2 DAY), NULL, NULL, NULL, NULL, '', '2026-11-25 21:10:00'),
  (4019, '202611250019', 3006, 0, 158.00, 0.00, 158.00, '方糖', '13400006666', '北京市', '北京市', '朝阳区', '望京西路 48 号院 6 号楼 901', '', '', 'OFFLINE', '', NULL, '', '', DATE_ADD(NOW(), INTERVAL 2 DAY), NULL, NULL, NULL, NULL, '', '2026-11-25 22:05:00'),
  (4020, '202611190020', 3007, 5, 99.00, 0.00, 99.00, '沈知白', '13300007777', '浙江省', '宁波市', '鄞州区', '南部商务区水街 5 号 1203', '', '', 'OFFLINE', '', NULL, '', '', DATE_ADD('2026-11-19 09:30:00', INTERVAL 30 MINUTE), NULL, NULL, NULL, '2026-11-19 10:00:00', '超时未支付', '2026-11-19 09:30:00'),
  (4021, '202611230021', 3008, 5, 118.00, 0.00, 118.00, '许一', '13200008888', '福建省', '厦门市', '思明区', '环岛东路 1699 号 3 栋 501', '', '', 'OFFLINE', '', NULL, '', '', DATE_ADD('2026-11-23 16:44:00', INTERVAL 30 MINUTE), NULL, NULL, NULL, '2026-11-23 17:10:00', '用户取消：临时不需要', '2026-11-23 16:44:00');

INSERT INTO `order_items` (`order_id`,`product_id`,`product_name`,`product_image`,`spec_text`,`price`,`quantity`,`subtotal`,`created_at`) VALUES
  (4007, 1013, '白牡丹白茶茶包礼盒', '/uploads/demo/1013.jpg', '12 包', 88.00, 1, 88.00, '2026-10-28 15:20:00'),
  (4007, 1017, '折叠露营杯 300ml', '/uploads/demo/1017.jpg', '沙色', 59.00, 1, 59.00, '2026-10-28 15:20:00'),
  (4008, 1015, '冬日咖啡礼盒（豆+杯+卡）', '/uploads/demo/1015.jpg', '中度烘焙', 168.00, 1, 168.00, '2026-11-02 09:05:00'),
  (4009, 1011, '冷萃咖啡液 6 瓶装', '/uploads/demo/1011.jpg', '无糖', 99.00, 2, 198.00, '2026-11-08 20:14:00'),
  (4009, 1018, '牛皮纸手账本 A5', '/uploads/demo/1018.jpg', '方格', 36.00, 1, 36.00, '2026-11-08 20:14:00'),
  (4010, 1014, '白瓷盖碗 150ml', '/uploads/demo/1014.jpg', '月白', 139.00, 1, 139.00, '2026-11-12 13:48:00'),
  (4011, 1012, '手冲电子秤（带计时）', '/uploads/demo/1012.jpg', '', 129.00, 1, 129.00, '2026-11-16 11:32:00'),
  (4012, 1016, '香薰扩香石套装', '/uploads/demo/1016.jpg', '雪松', 79.00, 1, 79.00, '2026-11-20 09:26:00'),
  (4013, 1013, '白牡丹白茶茶包礼盒', '/uploads/demo/1013.jpg', '24 包', 88.00, 2, 176.00, '2026-11-22 18:02:00'),
  (4014, 1017, '折叠露营杯 300ml', '/uploads/demo/1017.jpg', '军绿', 59.00, 3, 177.00, '2026-11-24 10:44:00'),
  (4015, 1015, '冬日咖啡礼盒（豆+杯+卡）', '/uploads/demo/1015.jpg', '深度烘焙', 168.00, 1, 168.00, '2026-11-24 20:18:00'),
  (4016, 1018, '牛皮纸手账本 A5', '/uploads/demo/1018.jpg', '横线', 36.00, 2, 72.00, '2026-11-25 10:08:00'),
  (4017, 1012, '手冲电子秤（带计时）', '/uploads/demo/1012.jpg', '', 129.00, 1, 129.00, '2026-11-25 14:22:00'),
  (4017, 1011, '冷萃咖啡液 6 瓶装', '/uploads/demo/1011.jpg', '微糖', 99.00, 1, 99.00, '2026-11-25 14:22:00'),
  (4018, 1014, '白瓷盖碗 150ml', '/uploads/demo/1014.jpg', '青灰', 139.00, 1, 139.00, '2026-11-25 21:10:00'),
  (4019, 1016, '香薰扩香石套装', '/uploads/demo/1016.jpg', '白茶', 79.00, 2, 158.00, '2026-11-25 22:05:00'),
  (4020, 1011, '冷萃咖啡液 6 瓶装', '/uploads/demo/1011.jpg', '无糖', 99.00, 1, 99.00, '2026-11-19 09:30:00'),
  (4021, 1017, '折叠露营杯 300ml', '/uploads/demo/1017.jpg', '沙色', 59.00, 2, 118.00, '2026-11-23 16:44:00');

-- ------------------------------------------------------------
-- v1.1：为新增商品生成 SKU / 库存 / 期初流水
-- ------------------------------------------------------------
INSERT INTO `product_sku` (`product_id`, `spec_text`, `price`, `status`, `sort`)
SELECT p.`id`, jt.`opt`, p.`price`, 1, jt.`idx`
FROM `products` p
JOIN JSON_TABLE(
        CAST(CASE WHEN JSON_VALID(p.`spec_options`) THEN p.`spec_options` ELSE '[]' END AS JSON),
        '$[*]' COLUMNS (`idx` FOR ORDINALITY, `opt` VARCHAR(64) PATH '$')
     ) jt
WHERE p.`spec_type` <> 0 AND JSON_LENGTH(p.`spec_options`) > 0
  AND NOT EXISTS (SELECT 1 FROM `product_sku` s WHERE s.`product_id` = p.`id`);

INSERT INTO `product_sku` (`product_id`, `spec_text`, `price`, `status`, `sort`)
SELECT p.`id`, '', p.`price`, 1, 0
FROM `products` p
WHERE NOT EXISTS (SELECT 1 FROM `product_sku` s WHERE s.`product_id` = p.`id`);

INSERT INTO `inventories` (`product_id`, `sku_id`, `stock`)
SELECT s.`product_id`, s.`id`,
       CASE WHEN s.`sort` = m.`min_sort`
            THEN p.`total_stock` - FLOOR(p.`total_stock` / c.`cnt`) * (c.`cnt` - 1)
            ELSE FLOOR(p.`total_stock` / c.`cnt`) END
FROM `product_sku` s
JOIN `products` p ON p.`id` = s.`product_id`
JOIN (SELECT `product_id`, MIN(`sort`) AS `min_sort` FROM `product_sku` GROUP BY `product_id`) m
     ON m.`product_id` = s.`product_id`
JOIN (SELECT `product_id`, COUNT(*) AS `cnt` FROM `product_sku` GROUP BY `product_id`) c
     ON c.`product_id` = s.`product_id`
WHERE s.`product_id` BETWEEN 1011 AND 1099
  AND NOT EXISTS (SELECT 1 FROM `inventories` i WHERE i.`sku_id` = s.`id`);

INSERT INTO `inventory_logs`
  (`product_id`, `sku_id`, `type`, `change_qty`, `before_stock`, `after_stock`, `biz_type`, `biz_no`, `operator`, `remark`)
SELECT `product_id`, `sku_id`, 1, `stock`, 0, `stock`, 'INIT', CONCAT('INIT-', `sku_id`), 'SYSTEM', '演示数据初始化'
FROM `inventories`
WHERE `product_id` BETWEEN 1011 AND 1099
  AND NOT EXISTS (
    SELECT 1 FROM `inventory_logs` l
    WHERE l.`sku_id` = `inventories`.`sku_id` AND l.`type` = 1
  );

UPDATE `products` p
SET p.`total_stock` = (SELECT COALESCE(SUM(i.`stock`), 0) FROM `inventories` i WHERE i.`product_id` = p.`id`),
    p.`price` = (SELECT MIN(s.`price`) FROM `product_sku` s WHERE s.`product_id` = p.`id`)
WHERE p.`id` BETWEEN 1011 AND 1099;

UPDATE `order_items` oi
JOIN `product_sku` s ON s.`product_id` = oi.`product_id` AND s.`spec_text` = oi.`spec_text`
SET oi.`sku_id` = s.`id`
WHERE oi.`order_id` BETWEEN 4007 AND 4099 AND oi.`sku_id` = 0;