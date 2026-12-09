-- ============================================================
-- V10__program_course_week_type.sql
-- 目标库：MySQL 8.0
-- 内容：培养方案课程增加「周次类型」，支持单周 / 双周上课
-- 依赖：V9 已执行
-- 幂等：先查 information_schema，可重复执行
-- ============================================================

SET NAMES utf8mb4;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_program_course' AND COLUMN_NAME = 'week_type');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE hxt_program_course ADD COLUMN week_type TINYINT NOT NULL DEFAULT 0 COMMENT ''周次类型 0全周 1单周 2双周'' AFTER weekly_slots',
    'SELECT ''hxt_program_course.week_type 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 存量数据：全部按全周处理（默认值已覆盖，这里只做一次显式确认输出）
SELECT COUNT(*) AS program_course_rows,
       SUM(CASE WHEN week_type = 0 THEN 1 ELSE 0 END) AS all_week,
       SUM(CASE WHEN week_type = 1 THEN 1 ELSE 0 END) AS odd_week,
       SUM(CASE WHEN week_type = 2 THEN 1 ELSE 0 END) AS even_week
FROM hxt_program_course;
