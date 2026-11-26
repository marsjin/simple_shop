-- v1.2 迁移：访问日志支持接口入参/出参记录（需以 root 执行 DDL）
USE `simple_shop`;
SET NAMES utf8mb4;

ALTER TABLE `access_logs`
  ADD COLUMN `log_type`       VARCHAR(16) NOT NULL DEFAULT 'PAGE' COMMENT '类型：PAGE 页面 / API 接口' AFTER `source`,
  ADD COLUMN `request_method` VARCHAR(10) NOT NULL DEFAULT '' COMMENT '接口请求方法' AFTER `page_title`,
  ADD COLUMN `request_params` TEXT        NULL COMMENT '接口入参（查询参数 + 请求体）' AFTER `request_method`,
  ADD COLUMN `response_body`  MEDIUMTEXT  NULL COMMENT '接口出参（响应体）' AFTER `request_params`,
  ADD COLUMN `http_status`    INT         NULL COMMENT 'HTTP 状态码' AFTER `response_body`,
  ADD COLUMN `duration_ms`    INT         NULL COMMENT '接口耗时（毫秒）' AFTER `http_status`;

ALTER TABLE `access_logs`
  ADD KEY `idx_type_created` (`log_type`, `created_at`);
