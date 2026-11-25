-- 访问日志演示数据（需先执行 migration_access_log.sql）
-- 可重复执行，只清理 id 1-99
USE `simple_shop`;

DELETE FROM `access_logs` WHERE id BETWEEN 1 AND 99;

INSERT INTO `access_logs` (`id`,`source`,`page_path`,`page_title`,`user_id`,`admin_id`,`ip`,`user_agent`,`referer`,`created_at`) VALUES
  (1,  'FRONTEND', '/',            '首页',      NULL, NULL, '192.168.1.12', 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148', '', '2026-11-19 09:12:03'),
  (2,  'FRONTEND', '/product/1001', '商品详情',  NULL, NULL, '192.168.1.12', 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148', 'http://localhost:5173/', '2026-11-19 09:13:21'),
  (3,  'ADMIN',    '/products',     '商品管理',  NULL, 1,    '192.168.1.20', 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/120.0 Safari/537.36', 'http://localhost:5174/login', '2026-11-20 10:02:11'),
  (4,  'ADMIN',    '/orders',       '订单管理',  NULL, 1,    '192.168.1.20', 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/120.0 Safari/537.36', 'http://localhost:5174/products', '2026-11-20 10:06:48'),
  (5,  'FRONTEND', '/orders',       '我的订单',  3001, NULL, '192.168.1.12', 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148', 'http://localhost:5173/me', '2026-11-21 14:25:36'),
  (6,  'FRONTEND', '/',             '首页',      3002, NULL, '10.0.0.38',  'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/119.0 Mobile Safari/537.36', '', '2026-11-21 20:41:12'),
  (7,  'FRONTEND', '/product/1003', '商品详情',  3002, NULL, '10.0.0.38',  'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/119.0 Mobile Safari/537.36', 'http://localhost:5173/', '2026-11-21 20:42:05'),
  (8,  'ADMIN',    '/users',        '用户管理',  NULL, 1,    '192.168.1.20', 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/120.0 Safari/537.36', 'http://localhost:5174/orders', '2026-11-22 09:30:27'),
  (9,  'ADMIN',    '/access-logs',  '访问日志',  NULL, 1,    '192.168.1.20', 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/120.0 Safari/537.36', 'http://localhost:5174/users', '2026-11-22 09:32:50'),
  (10, 'FRONTEND', '/',             '首页',      3003, NULL, '192.168.1.15', 'Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148', '', '2026-11-23 11:05:44'),
  (11, 'FRONTEND', '/checkout',     '确认订单',  3003, NULL, '192.168.1.15', 'Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148', 'http://localhost:5173/product/1005', '2026-11-23 11:08:19'),
  (12, 'FRONTEND', '/order/202611230021', '订单详情', 3003, NULL, '192.168.1.15', 'Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148', 'http://localhost:5173/pay/202611230021', '2026-11-23 11:10:02'),
  (13, 'ADMIN',    '/orders',       '订单管理',  NULL, 1,    '192.168.1.20', 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/120.0 Safari/537.36', 'http://localhost:5174/products', '2026-11-24 16:20:33'),
  (14, 'FRONTEND', '/me',           '我的',      3001, NULL, '192.168.1.12', 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148', 'http://localhost:5173/orders', '2026-11-25 08:47:16');
