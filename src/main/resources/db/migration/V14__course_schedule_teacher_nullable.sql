-- ============================================================
-- V14__course_schedule_teacher_nullable.sql
-- 目标库：MySQL 8.0
-- 内容：排课记录允许暂时没有任课教师（先排时间、后定教师）
-- 依赖：V13 已执行
-- 幂等：先查 IS_NULLABLE，已经是可空就跳过
-- ============================================================

SET NAMES utf8mb4;

SET @nullable := (SELECT IS_NULLABLE FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_schedule' AND COLUMN_NAME = 'teacher_id');
SET @sql := IF(@nullable = 'NO',
    'ALTER TABLE course_schedule MODIFY COLUMN teacher_id INT UNSIGNED NULL COMMENT ''任课教师（可空：先排时间后定人）''',
    'SELECT ''course_schedule.teacher_id 已可空'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SELECT IS_NULLABLE AS teacher_nullable FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_schedule' AND COLUMN_NAME = 'teacher_id';
