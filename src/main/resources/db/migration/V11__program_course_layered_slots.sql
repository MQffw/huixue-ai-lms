-- ============================================================
-- V11__program_course_layered_slots.sql
-- 目标库：MySQL 8.0
-- 内容：把「每周大节 + 周次类型」改成「单周大节 + 双周大节 + 教学周数」
-- 依赖：V10 已执行
-- 幂等：加列、回填、删列都先查 information_schema，可重复执行；
--       回填只在「首次加列」时执行一次，不会覆盖之后的人工修改
-- ============================================================

SET NAMES utf8mb4;

-- ------------------------------------------------------------
-- 1. 新增三列
-- ------------------------------------------------------------
SET @added := (SELECT COUNT(*) = 0 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_program_course' AND COLUMN_NAME = 'slots_odd');
SET @sql := IF(@added = 1,
    'ALTER TABLE hxt_program_course ADD COLUMN slots_odd TINYINT NOT NULL DEFAULT 1 COMMENT ''单周大节数'' AFTER weekly_slots',
    'SELECT ''hxt_program_course.slots_odd 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_program_course' AND COLUMN_NAME = 'slots_even');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE hxt_program_course ADD COLUMN slots_even TINYINT NOT NULL DEFAULT 1 COMMENT ''双周大节数'' AFTER slots_odd',
    'SELECT ''hxt_program_course.slots_even 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_program_course' AND COLUMN_NAME = 'teach_weeks');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE hxt_program_course ADD COLUMN teach_weeks TINYINT NOT NULL DEFAULT 16 COMMENT ''教学周数'' AFTER slots_even',
    'SELECT ''hxt_program_course.teach_weeks 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 2. 回填（只在首次加列时执行）
--    全周：两列相等；单周：双周为 0；双周：单周为 0
-- ------------------------------------------------------------
SET @sql := IF(@added = 1,
    'UPDATE hxt_program_course SET
        slots_odd  = CASE WHEN week_type = 2 THEN 0 ELSE COALESCE(NULLIF(weekly_slots, 0), 1) END,
        slots_even = CASE WHEN week_type = 1 THEN 0 ELSE COALESCE(NULLIF(weekly_slots, 0), 1) END,
        teach_weeks = 16',
    'SELECT ''跳过回填'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 3. 删除旧列（数据已回填到新列，避免两处口径打架）
-- ------------------------------------------------------------
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_program_course' AND COLUMN_NAME = 'week_type');
SET @sql := IF(@has_col = 1,
    'ALTER TABLE hxt_program_course DROP COLUMN week_type',
    'SELECT ''hxt_program_course.week_type 已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_program_course' AND COLUMN_NAME = 'weekly_slots');
SET @sql := IF(@has_col = 1,
    'ALTER TABLE hxt_program_course DROP COLUMN weekly_slots',
    'SELECT ''hxt_program_course.weekly_slots 已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SELECT id, course_id, credit, hours, teach_weeks, slots_odd, slots_even
FROM hxt_program_course ORDER BY id;
