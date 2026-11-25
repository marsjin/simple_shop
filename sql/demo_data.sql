-- 演示数据：商品 / 分类 / 用户 / 地址 / 订单
-- 注意：脚本会清空上述业务表后重新写入，请勿在有真实数据的库执行
USE `simple_shop`;
SET NAMES utf8mb4;

DELETE FROM `cart_items`;
DELETE FROM `inventory_logs`;
DELETE FROM `inventories`;
DELETE FROM `product_sku`;
DELETE FROM `order_items`;
DELETE FROM `orders`;
DELETE FROM `user_addresses`;
DELETE FROM `users`;
DELETE FROM `products`;
DELETE FROM `categories`;

-- 店铺设置：满 99 包邮，运费 8 元，用于演示运费计算
UPDATE `shop_settings` SET shop_name='极简商城', freight_type=2, freight_fixed=8.00, freight_free_threshold=99.00, pay_account_text='转账备注请填写订单号后 6 位', service_contact='微信：simple_shop_kf（工作日 9:00-18:00）' WHERE id=1;

-- 三级分类树：一级(20xx) → 二级(21xx) → 三级末级(22xx)，商品只挂到三级末级
INSERT INTO `categories` (`id`,`parent_id`,`level`,`path`,`name`,`sort`,`show_in_nav`,`status`) VALUES
  (2001, 0, 1, '/2001/', '手冲咖啡', 1, 1, 1),
  (2002, 0, 1, '/2002/', '香氛蜡烛', 2, 1, 1),
  (2003, 0, 1, '/2003/', '随行杯壶', 3, 1, 1),
  (2004, 0, 1, '/2004/', '桌面文具', 4, 1, 1),
  (2005, 0, 1, '/2005/', '茶与器物', 5, 1, 1),
  (2006, 0, 1, '/2006/', '节日礼盒', 6, 1, 1),
  (2101, 2001, 2, '/2001/2101/', '咖啡豆', 1, 1, 1),
  (2102, 2001, 2, '/2001/2102/', '冲煮器具', 2, 1, 1),
  (2103, 2001, 2, '/2001/2103/', '咖啡礼盒', 3, 1, 1),
  (2104, 2002, 2, '/2002/2104/', '香氛蜡烛', 1, 1, 1),
  (2105, 2003, 2, '/2003/2105/', '保温杯壶', 1, 1, 1),
  (2106, 2003, 2, '/2003/2106/', '咖啡杯', 2, 1, 1),
  (2107, 2004, 2, '/2004/2107/', '本册文具', 1, 1, 1),
  (2108, 2004, 2, '/2004/2108/', '桌面摆件', 2, 1, 1),
  (2109, 2005, 2, '/2005/2109/', '茶叶', 1, 1, 1),
  (2110, 2005, 2, '/2005/2110/', '茶具', 2, 1, 1),
  (2111, 2006, 2, '/2006/2111/', '节日礼盒', 1, 1, 1),
  (2201, 2101, 3, '/2001/2101/2201/', '单品咖啡豆', 1, 1, 1),
  (2202, 2101, 3, '/2001/2101/2202/', '咖啡液/即饮', 2, 1, 1),
  (2203, 2102, 3, '/2001/2102/2203/', '滤杯/滤器', 1, 1, 1),
  (2204, 2102, 3, '/2001/2102/2204/', '计量器具', 2, 1, 1),
  (2205, 2103, 3, '/2001/2103/2205/', '入门套装', 1, 1, 1),
  (2206, 2104, 3, '/2002/2104/2206/', '大豆蜡蜡烛', 1, 1, 1),
  (2207, 2104, 3, '/2002/2104/2207/', '无火扩香', 2, 1, 1),
  (2208, 2105, 3, '/2003/2105/2208/', '保温杯', 1, 1, 1),
  (2209, 2105, 3, '/2003/2105/2209/', '便携/露营杯', 2, 1, 1),
  (2210, 2106, 3, '/2003/2106/2210/', '手冲咖啡杯', 1, 1, 1),
  (2211, 2107, 3, '/2004/2107/2211/', '手账本册', 1, 1, 1),
  (2212, 2107, 3, '/2004/2107/2212/', '笔袋收纳', 2, 1, 1),
  (2213, 2108, 3, '/2004/2108/2213/', '书签', 1, 1, 1),
  (2214, 2109, 3, '/2005/2109/2214/', '白茶', 1, 1, 1),
  (2215, 2110, 3, '/2005/2110/2215/', '盖碗/茶器', 1, 1, 1),
  (2216, 2111, 3, '/2006/2111/2216/', '咖啡礼盒', 1, 1, 1);

INSERT INTO `products` (`id`,`category_id`,`name`,`cover_image`,`images`,`price`,`total_stock`,`sales`,`description`,`spec_type`,`spec_options`,`status`,`sold_out_hidden`,`sort`,`created_at`) VALUES
  (1001, 2201, '云南日晒小粒咖啡豆 250g', '/uploads/demo/1001.jpg', '["/uploads/demo/1001.jpg"]', 68.00, 46, 128, '云南保山高海拔庄园日晒处理，坚果与红糖甜感明显，尾段带一点柑橘酸质。
建议手冲比例 1:15，水温 90-92℃，研磨度中细。
下单后 48 小时内烘焙发货，开封后请密封避光保存，赏味期 45 天。', 1, '["中度烘焙","深度烘焙"]', 1, 1, 1, '2026-11-10 10:00:00'),
  (1002, 2203, '陶瓷手冲滤杯 V60', '/uploads/demo/1002.jpg', '["/uploads/demo/1002.jpg"]', 89.00, 23, 64, '高温烧制陶瓷滤杯，螺旋导流筋让萃取更均匀，适配 01/02 号滤纸。
杯口直径 10cm，可搭配 300-600ml 分享壶使用。
手工上釉，每只釉面纹理略有差异，属正常工艺特征。', 1, '["月光白","燕麦色"]', 1, 1, 2, '2026-11-11 10:00:00'),
  (1003, 2205, '手冲入门礼盒（豆+滤杯+滤纸）', '/uploads/demo/1003.jpg', '["/uploads/demo/1003.jpg"]', 199.00, 12, 37, '一套可以立刻开始手冲的组合：250g 咖啡豆 + 陶瓷滤杯 + 100 张原色滤纸。
礼盒含手冲参数卡片，新手照着做也能稳定出品。
适合作为入门礼物，包装为可回收牛皮纸盒。', 0, '[]', 1, 1, 3, '2026-11-12 10:00:00'),
  (1004, 2206, '雪松木质香氛蜡烛 180g', '/uploads/demo/1004.jpg', '["/uploads/demo/1004.jpg"]', 128.00, 58, 203, '天然大豆蜡与木质芯，燃烧时带轻微噼啪声，木质调沉稳不甜腻。
净含量 180g，燃烧时长约 40 小时。
首次点燃建议燃烧至表面完全融化，避免形成记忆圈。', 1, '["雪松","白茶","无花果"]', 1, 1, 1, '2026-11-13 10:00:00'),
  (1005, 2206, '大豆蜡旅行蜡烛 60g', '/uploads/demo/1005.jpg', '["/uploads/demo/1005.jpg"]', 49.00, 6, 311, '60g 小罐装，适合出差与短途旅行携带。
天然大豆蜡，无烟少黑烟，燃烧约 12 小时。
铁罐可回收，也可留作收纳小物。', 1, '["白茶","鼠尾草"]', 1, 1, 2, '2026-11-14 10:00:00'),
  (1006, 2208, '316 不锈钢保温杯 480ml', '/uploads/demo/1006.jpg', '["/uploads/demo/1006.jpg"]', 159.00, 34, 96, '316 医用级不锈钢内胆，24 小时保冷、12 小时保温。
480ml 容量，杯口适配大多数车载杯架，单手开合。
杯盖可拆洗，不建议放入洗碗机。', 1, '["雾灰","奶白","墨绿"]', 1, 1, 1, '2026-11-15 10:00:00'),
  (1007, 2210, '便携手冲咖啡杯', '/uploads/demo/1007.jpg', '["/uploads/demo/1007.jpg"]', 119.00, 0, 152, '滤杯与杯身一体，办公室或露营都能随时手冲一杯。
容量 350ml，双层杯壁防烫。
本期补货中，可先收藏关注。', 1, '["白色"]', 1, 0, 2, '2026-11-16 10:00:00'),
  (1008, 2213, '黄铜书签套装（3 枚）', '/uploads/demo/1008.jpg', '["/uploads/demo/1008.jpg"]', 39.00, 120, 88, '黄铜材质，随使用氧化出自然包浆，越用越有味道。
一套 3 枚，附棉麻收纳袋，适合作为小礼物。
尺寸 12 × 2.5cm，边缘做圆角处理。', 0, '[]', 1, 1, 1, '2026-11-17 10:00:00'),
  (1009, 2212, '帆布收纳笔袋', '/uploads/demo/1009.jpg', '["/uploads/demo/1009.jpg"]', 45.00, 67, 45, '16 安帆布，内衬防水涂层，可装下 20 支笔与小物。
底部加宽设计，立放在桌面上不塌陷。
可机洗，建议装入洗衣袋。', 1, '["米白","藏青"]', 1, 1, 2, '2026-11-18 10:00:00'),
  (1010, 2212, '胡桃木桌面收纳盒', '/uploads/demo/1010.jpg', '["/uploads/demo/1010.jpg"]', 98.00, 18, 27, '北美黑胡桃实木，分区收纳笔、便签与数据线。
表面木蜡油处理，触感温润，无刺鼻气味。
尺寸 24 × 12 × 6cm，底部带防滑垫。', 0, '[]', 1, 1, 3, '2026-11-19 10:00:00');

INSERT INTO `users` (`id`,`phone`,`nickname`,`status`,`last_login_at`,`created_at`) VALUES
  (3001, '13800001111', '林小满', 1, '2026-11-18 09:12:00', '2026-11-15 10:00:00'),
  (3002, '13900002222', '陈屿', 1, '2026-11-21 20:35:00', '2026-11-15 10:00:00'),
  (3003, '13700003333', '周未', 1, '2026-11-23 11:08:00', '2026-11-15 10:00:00');

INSERT INTO `user_addresses` (`id`,`user_id`,`receiver_name`,`receiver_phone`,`province`,`city`,`district`,`detail`,`is_default`) VALUES
  (5001, 3001, '林小满', '13800001111', '浙江省', '杭州市', '西湖区', '文三路 478 号 A 座 1201', 1),
  (5002, 3002, '陈屿', '13900002222', '上海市', '上海市', '徐汇区', '漕溪北路 88 号 5 楼', 1),
  (5003, 3003, '周未', '13700003333', '广东省', '深圳市', '南山区', '科苑南路 2666 号 3 栋 802', 1);

INSERT INTO `orders` (`id`,`order_no`,`user_id`,`status`,`goods_amount`,`freight_amount`,`pay_amount`,`receiver_name`,`receiver_phone`,`receiver_province`,`receiver_city`,`receiver_district`,`receiver_detail`,`remark`,`admin_remark`,`pay_method`,`proof_url`,`proof_uploaded_at`,`tracking_company`,`tracking_no`,`pay_expire_at`,`paid_at`,`shipped_at`,`completed_at`,`cancelled_at`,`cancel_reason`,`created_at`) VALUES
  (4001, '202611180001', 3001, 4, 196.00, 0.00, 196.00, '林小满', '13800001111', '浙江省', '杭州市', '西湖区', '文三路 478 号 A 座 1201', '麻烦包装结实一点', '', 'OFFLINE', '', NULL, '顺丰速运', 'SF1403278856', DATE_ADD('2026-11-18 10:30:00', INTERVAL 30 MINUTE), '2026-11-18 10:42:00', '2026-11-19 15:20:00', '2026-11-21 09:05:00', NULL, '', '2026-11-18 10:30:00'),
  (4002, '202611210002', 3002, 3, 159.00, 0.00, 159.00, '陈屿', '13900002222', '上海市', '上海市', '徐汇区', '漕溪北路 88 号 5 楼', '', '', 'OFFLINE', '', NULL, '顺丰速运', 'SF1403278891', DATE_ADD('2026-11-21 20:36:00', INTERVAL 30 MINUTE), '2026-11-21 20:48:00', '2026-11-23 10:12:00', NULL, NULL, '', '2026-11-21 20:36:00'),
  (4003, '202611240003', 3001, 2, 98.00, 8.00, 106.00, '林小满', '13800001111', '浙江省', '杭州市', '西湖区', '文三路 478 号 A 座 1201', '', '', 'OFFLINE', '', NULL, '', '', DATE_ADD('2026-11-24 09:12:00', INTERVAL 30 MINUTE), '2026-11-24 09:20:00', NULL, NULL, NULL, '', '2026-11-24 09:12:00'),
  (4004, '202611250004', 3003, 1, 199.00, 0.00, 199.00, '周未', '13700003333', '广东省', '深圳市', '南山区', '科苑南路 2666 号 3 栋 802', '已微信转账，备注后 6 位为 250004', '', 'OFFLINE', '', '2026-11-25 09:02:00', '', '', DATE_ADD('2026-11-25 08:40:00', INTERVAL 30 MINUTE), NULL, NULL, NULL, NULL, '', '2026-11-25 08:40:00'),
  (4005, '202611250005', 3002, 0, 78.00, 8.00, 86.00, '陈屿', '13900002222', '上海市', '上海市', '徐汇区', '漕溪北路 88 号 5 楼', '', '', 'OFFLINE', '', NULL, '', '', DATE_ADD('2026-11-25 09:30:00', INTERVAL 1 DAY), NULL, NULL, NULL, NULL, '', '2026-11-25 09:30:00'),
  (4006, '202611230006', 3003, 5, 89.00, 8.00, 97.00, '周未', '13700003333', '广东省', '深圳市', '南山区', '科苑南路 2666 号 3 栋 802', '', '', 'OFFLINE', '', NULL, '', '', DATE_ADD('2026-11-23 14:05:00', INTERVAL 30 MINUTE), NULL, NULL, NULL, '2026-11-23 14:35:00', '超时未支付', '2026-11-23 14:05:00');

INSERT INTO `order_items` (`order_id`,`product_id`,`product_name`,`product_image`,`spec_text`,`price`,`quantity`,`subtotal`,`created_at`) VALUES
  (4001, 1001, '云南日晒小粒咖啡豆 250g', '/uploads/demo/1001.jpg', '中度烘焙', 68.00, 1, 68.00, '2026-11-18 10:30:00'),
  (4001, 1004, '雪松木质香氛蜡烛 180g', '/uploads/demo/1004.jpg', '雪松', 128.00, 1, 128.00, '2026-11-18 10:30:00'),
  (4002, 1006, '316 不锈钢保温杯 480ml', '/uploads/demo/1006.jpg', '雾灰', 159.00, 1, 159.00, '2026-11-21 20:36:00'),
  (4003, 1005, '大豆蜡旅行蜡烛 60g', '/uploads/demo/1005.jpg', '白茶', 49.00, 2, 98.00, '2026-11-24 09:12:00'),
  (4004, 1003, '手冲入门礼盒（豆+滤杯+滤纸）', '/uploads/demo/1003.jpg', '', 199.00, 1, 199.00, '2026-11-25 08:40:00'),
  (4005, 1008, '黄铜书签套装（3 枚）', '/uploads/demo/1008.jpg', '', 39.00, 2, 78.00, '2026-11-25 09:30:00'),
  (4006, 1002, '陶瓷手冲滤杯 V60', '/uploads/demo/1002.jpg', '月光白', 89.00, 1, 89.00, '2026-11-23 14:05:00');

-- ------------------------------------------------------------
-- v1.1：按规格项生成 SKU，并把 total_stock 均分到 SKU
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
WHERE NOT EXISTS (SELECT 1 FROM `inventories` i WHERE i.`sku_id` = s.`id`);

INSERT INTO `inventory_logs`
  (`product_id`, `sku_id`, `type`, `change_qty`, `before_stock`, `after_stock`, `biz_type`, `biz_no`, `operator`, `remark`)
SELECT `product_id`, `sku_id`, 1, `stock`, 0, `stock`, 'INIT', CONCAT('INIT-', `sku_id`), 'SYSTEM', '演示数据初始化'
FROM `inventories`
WHERE NOT EXISTS (
  SELECT 1 FROM `inventory_logs` l
  WHERE l.`sku_id` = `inventories`.`sku_id` AND l.`type` = 1
);

UPDATE `products` p
SET p.`total_stock` = (SELECT COALESCE(SUM(i.`stock`), 0) FROM `inventories` i WHERE i.`product_id` = p.`id`),
    p.`price` = (SELECT MIN(s.`price`) FROM `product_sku` s WHERE s.`product_id` = p.`id`);

UPDATE `order_items` oi
JOIN `product_sku` s ON s.`product_id` = oi.`product_id` AND s.`spec_text` = oi.`spec_text`
SET oi.`sku_id` = s.`id`
WHERE oi.`sku_id` = 0;
