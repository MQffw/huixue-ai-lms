-- ============================================================
-- V12__drop_program_course_slot_fields.sql
-- 目标库：MySQL 8.0
-- 内容：培养方案课程只保留「学时」一个输入，教学周数与单/双周节次改由排课时推断
-- 依赖：V11 已执行
-- 幂等：删列前先查 information_schema，可重复执行
-- ============================================================

SET NAMES utf8mb4;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_program_course' AND COLUMN_NAME = 'slots_odd');
SET @sql := IF(@has_col = 1,
    'ALTER TABLE hxt_program_course DROP COLUMN slots_odd',
    'SELECT ''hxt_program_course.slots_odd 已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_program_course' AND COLUMN_NAME = 'slots_even');
SET @sql := IF(@has_col = 1,
    'ALTER TABLE hxt_program_course DROP COLUMN slots_even',
    'SELECT ''hxt_program_course.slots_even 已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_program_course' AND COLUMN_NAME = 'teach_weeks');
SET @sql := IF(@has_col = 1,
    'ALTER TABLE hxt_program_course DROP COLUMN teach_weeks',
    'SELECT ''hxt_program_course.teach_weeks 已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SELECT id, course_id, term_no, credit, hours FROM hxt_program_course ORDER BY id;
