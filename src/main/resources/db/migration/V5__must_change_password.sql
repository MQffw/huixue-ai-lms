-- ============================================================
-- V5__must_change_password.sql
-- 目标库：MySQL 8.0（127.0.0.1:3307 / huixuetong）
--
-- 需求：管理员可把教师/学生密码重置为默认密码，
--       被重置的账号下次登录必须先改密码。
--
-- 执行前备份：backup/huixuetong_before_V5_<时间戳>.sql
-- ============================================================

SET NAMES utf8mb4;

-- ------------------------------------------------------------
-- 1. emp / student 增加「必须改密」标记
-- ------------------------------------------------------------
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emp' AND COLUMN_NAME = 'must_change_password');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE emp ADD COLUMN must_change_password TINYINT NOT NULL DEFAULT 0 COMMENT ''1=下次登录必须修改密码'' AFTER password',
    'SELECT ''emp.must_change_password 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student' AND COLUMN_NAME = 'must_change_password');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE student ADD COLUMN must_change_password TINYINT NOT NULL DEFAULT 0 COMMENT ''1=下次登录必须修改密码'' AFTER password',
    'SELECT ''student.must_change_password 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 2. 存量学生账号的初始密码由系统统一设为 123456，
--    首次登录应强制修改；教师账号保留各自原密码，不强制
-- ------------------------------------------------------------
UPDATE student SET must_change_password = 1;

-- ------------------------------------------------------------
-- 记账
-- ------------------------------------------------------------
INSERT INTO schema_version (version, description)
VALUES ('V5', 'must_change_password: 管理员重置密码后强制首次登录改密')
ON DUPLICATE KEY UPDATE description = VALUES(description);
