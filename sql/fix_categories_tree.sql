-- 分类数据修复：清理测试残留分类 + 补全三级分类树 + 迁移商品到末级分类
-- 纯 DML，可使用 simple_shop 用户执行；可重复执行（先删后插）
USE `simple_shop`;
SET NAMES utf8mb4;

-- 1) 清理两套测试残留分类（验证一级/二级/末级，无商品绑定）
DELETE FROM `categories` WHERE id IN (2007, 2008, 2009, 2010, 2011, 2012);
-- 清理本次要重建的二/三级分类（保证脚本可重复执行）
DELETE FROM `categories` WHERE id BETWEEN 2100 AND 2299;

-- 2) 补全二级分类（21xx）
INSERT INTO `categories` (`id`, `parent_id`, `level`, `path`, `name`, `sort`, `show_in_nav`, `status`) VALUES
  (2101, 2001, 2, '/2001/2101/', '咖啡豆',     1, 1, 1),
  (2102, 2001, 2, '/2001/2102/', '冲煮器具',   2, 1, 1),
  (2103, 2001, 2, '/2001/2103/', '咖啡礼盒',   3, 1, 1),
  (2104, 2002, 2, '/2002/2104/', '香氛蜡烛',   1, 1, 1),
  (2105, 2003, 2, '/2003/2105/', '保温杯壶',   1, 1, 1),
  (2106, 2003, 2, '/2003/2106/', '咖啡杯',     2, 1, 1),
  (2107, 2004, 2, '/2004/2107/', '本册文具',   1, 1, 1),
  (2108, 2004, 2, '/2004/2108/', '桌面摆件',   2, 1, 1),
  (2109, 2005, 2, '/2005/2109/', '茶叶',       1, 1, 1),
  (2110, 2005, 2, '/2005/2110/', '茶具',       2, 1, 1),
  (2111, 2006, 2, '/2006/2111/', '节日礼盒',   1, 1, 1);

-- 3) 补全三级末级分类（22xx），商品将挂载到这些末级下
INSERT INTO `categories` (`id`, `parent_id`, `level`, `path`, `name`, `sort`, `show_in_nav`, `status`) VALUES
  (2201, 2101, 3, '/2001/2101/2201/', '单品咖啡豆',   1, 1, 1),
  (2202, 2101, 3, '/2001/2101/2202/', '咖啡液/即饮',  2, 1, 1),
  (2203, 2102, 3, '/2001/2102/2203/', '滤杯/滤器',    1, 1, 1),
  (2204, 2102, 3, '/2001/2102/2204/', '计量器具',     2, 1, 1),
  (2205, 2103, 3, '/2001/2103/2205/', '入门套装',     1, 1, 1),
  (2206, 2104, 3, '/2002/2104/2206/', '大豆蜡蜡烛',   1, 1, 1),
  (2207, 2104, 3, '/2002/2104/2207/', '无火扩香',     2, 1, 1),
  (2208, 2105, 3, '/2003/2105/2208/', '保温杯',       1, 1, 1),
  (2209, 2105, 3, '/2003/2105/2209/', '便携/露营杯',  2, 1, 1),
  (2210, 2106, 3, '/2003/2106/2210/', '手冲咖啡杯',   1, 1, 1),
  (2211, 2107, 3, '/2004/2107/2211/', '手账本册',     1, 1, 1),
  (2212, 2107, 3, '/2004/2107/2212/', '笔袋收纳',     2, 1, 1),
  (2213, 2108, 3, '/2004/2108/2213/', '书签',         1, 1, 1),
  (2214, 2109, 3, '/2005/2109/2214/', '白茶',         1, 1, 1),
  (2215, 2110, 3, '/2005/2110/2215/', '盖碗/茶器',    1, 1, 1),
  (2216, 2111, 3, '/2006/2111/2216/', '咖啡礼盒',     1, 1, 1);

-- 4) 把现有商品迁移到对应的三级末级分类
UPDATE `products` SET `category_id` = 2201 WHERE `id` = 1001; -- 云南日晒小粒咖啡豆
UPDATE `products` SET `category_id` = 2203 WHERE `id` = 1002; -- 陶瓷手冲滤杯 V60
UPDATE `products` SET `category_id` = 2205 WHERE `id` = 1003; -- 手冲入门礼盒
UPDATE `products` SET `category_id` = 2206 WHERE `id` = 1004; -- 雪松木质香氛蜡烛
UPDATE `products` SET `category_id` = 2206 WHERE `id` = 1005; -- 大豆蜡旅行蜡烛
UPDATE `products` SET `category_id` = 2208 WHERE `id` = 1006; -- 316 不锈钢保温杯
UPDATE `products` SET `category_id` = 2210 WHERE `id` = 1007; -- 便携手冲咖啡杯
UPDATE `products` SET `category_id` = 2213 WHERE `id` = 1008; -- 黄铜书签套装
UPDATE `products` SET `category_id` = 2212 WHERE `id` = 1009; -- 帆布收纳笔袋
UPDATE `products` SET `category_id` = 2212 WHERE `id` = 1010; -- 胡桃木桌面收纳盒
UPDATE `products` SET `category_id` = 2202 WHERE `id` = 1011; -- 冷萃咖啡液
UPDATE `products` SET `category_id` = 2204 WHERE `id` = 1012; -- 手冲电子秤
UPDATE `products` SET `category_id` = 2214 WHERE `id` = 1013; -- 白牡丹白茶茶包礼盒
UPDATE `products` SET `category_id` = 2215 WHERE `id` = 1014; -- 白瓷盖碗
UPDATE `products` SET `category_id` = 2216 WHERE `id` = 1015; -- 冬日咖啡礼盒
UPDATE `products` SET `category_id` = 2207 WHERE `id` = 1016; -- 香薰扩香石套装
UPDATE `products` SET `category_id` = 2209 WHERE `id` = 1017; -- 折叠露营杯
UPDATE `products` SET `category_id` = 2211 WHERE `id` = 1018; -- 牛皮纸手账本

-- 5) 确保所有分类在前台展示（防止误关 show_in_nav 导致前台分类缺失，可重复执行）
UPDATE `categories` SET `show_in_nav` = 1 WHERE `deleted` = 0;
