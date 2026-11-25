-- ============================================================
-- 为应用创建独立的数据库账号（最小权限）
-- 执行方式（需要 root 或具备 GRANT 权限的账号）：
--   mysql -uroot -p < sql/create_user.sql
-- 前提：已执行 sql/schema.sql 建好 simple_shop 库
--
-- 注意：本文件会提交到仓库，因此不写真实密码。
-- 执行前请把下面的 CHANGE_ME_BeforeRun 替换为你自己的密码；
-- 即使账号已存在，ALTER USER 也会把密码重置为该值。
-- 应用侧密码请写在 application-local.yml 或 DB_PASSWORD 环境变量中。
-- ============================================================

-- localhost 与 127.0.0.1 各建一个，避免 MySQL 反向解析导致匹配不到
CREATE USER IF NOT EXISTS 'simple_shop'@'localhost' IDENTIFIED BY 'CHANGE_ME_BeforeRun';
CREATE USER IF NOT EXISTS 'simple_shop'@'127.0.0.1' IDENTIFIED BY 'CHANGE_ME_BeforeRun';

-- 重复执行时把密码重置为上面这个，保证脚本幂等
ALTER USER 'simple_shop'@'localhost' IDENTIFIED BY 'CHANGE_ME_BeforeRun';
ALTER USER 'simple_shop'@'127.0.0.1' IDENTIFIED BY 'CHANGE_ME_BeforeRun';

-- 业务只需要增删改查，不授予 DDL / DROP 权限
GRANT SELECT, INSERT, UPDATE, DELETE ON `simple_shop`.* TO 'simple_shop'@'localhost';
GRANT SELECT, INSERT, UPDATE, DELETE ON `simple_shop`.* TO 'simple_shop'@'127.0.0.1';

FLUSH PRIVILEGES;

-- 验证：应能查询业务表，但不能删库
SHOW GRANTS FOR 'simple_shop'@'localhost';
