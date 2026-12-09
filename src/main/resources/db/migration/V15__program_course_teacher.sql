-- ============================================================
-- V15__program_course_teacher.sql
-- 目标库：MySQL 8.0
-- 内容：培养方案课程可以单独指定任课教师（空则继承课程负责人），
--       并给演示数据补齐课程负责人，保证排课能反推出每个教师的课表
-- 依赖：V14 已执行
-- 幂等：加列前查 information_schema；回填只处理空值
-- ============================================================

SET NAMES utf8mb4;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_program_course' AND COLUMN_NAME = 'teacher_id');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE hxt_program_course ADD COLUMN teacher_id INT UNSIGNED NULL COMMENT ''本班这门课的任课教师，空则用课程负责人'' AFTER hours',
    'SELECT ''hxt_program_course.teacher_id 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_program_course' AND INDEX_NAME = 'idx_pc_teacher');
SET @sql := IF(@has_idx = 0,
    'ALTER TABLE hxt_program_course ADD KEY idx_pc_teacher (teacher_id)',
    'SELECT ''idx_pc_teacher 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 演示数据：把没有负责人的课程补上（只填空值，不覆盖已有人工设置）
-- 分配原则：避开已经承担较多课时的教师，便于演示工作量分布
-- ------------------------------------------------------------
UPDATE course SET teacher_id = 2 WHERE id = 1 AND teacher_id IS NULL;  -- Java基础
UPDATE course SET teacher_id = 3 WHERE id = 2 AND teacher_id IS NULL;  -- MySQL数据库
UPDATE course SET teacher_id = 4 WHERE id = 3 AND teacher_id IS NULL;  -- Spring Boot实战
UPDATE course SET teacher_id = 9 WHERE id = 7 AND teacher_id IS NULL;  -- Java高级与框架
UPDATE course SET teacher_id = 10 WHERE id = 8 AND teacher_id IS NULL; -- Spring Cloud微服务

SELECT co.id, co.name, co.teacher_id, e.name AS teacher_name, co.hours
FROM course co LEFT JOIN emp e ON e.id = co.teacher_id
ORDER BY co.id;
