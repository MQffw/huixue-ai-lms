-- ------------------------------------------------------------
-- V8：学生补「入学年份」（年级）+ 请假链路追溯所需索引
--
-- 背景：V7 把学号统一成「年份+身份码+5位序号」后，学号里的年份变成
--       "生成年份"而非"入学年份"，年级信息丢失。这里补独立列保留年级。
-- ------------------------------------------------------------

-- 1. student 增加 enroll_year（幂等）
SET @has_col := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student' AND COLUMN_NAME = 'enroll_year'
);
SET @ddl := IF(@has_col = 0,
    'ALTER TABLE student ADD COLUMN enroll_year SMALLINT UNSIGNED NULL COMMENT ''入学年份（年级）'' AFTER no',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. 回填：按 V7 迁移前的原始学号前缀还原年级
--    原 id 1-17 学号为 2022xxxxxx；id 18 为 2023001101
UPDATE student SET enroll_year = 2022 WHERE enroll_year IS NULL AND id BETWEEN 1 AND 17;
UPDATE student SET enroll_year = 2023 WHERE enroll_year IS NULL AND id = 18;

-- 3. 兜底：仍为空的按当前年份
UPDATE student SET enroll_year = YEAR(NOW()) WHERE enroll_year IS NULL;

-- 4. 索引：按年级统计/筛选
SET @has_idx := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student' AND INDEX_NAME = 'idx_student_enroll_year'
);
SET @ddl2 := IF(@has_idx = 0,
    'ALTER TABLE student ADD INDEX idx_student_enroll_year (enroll_year)',
    'SELECT 1');
PREPARE stmt2 FROM @ddl2; EXECUTE stmt2; DEALLOCATE PREPARE stmt2;

-- 5. 请假审批流水：链路查询按 leave_id 已有索引，这里补审批人检索
SET @has_idx3 := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_leave_approval' AND INDEX_NAME = 'idx_leave_approver'
);
SET @ddl3 := IF(@has_idx3 = 0,
    'ALTER TABLE hxt_leave_approval ADD INDEX idx_leave_approver (approver_emp_id)',
    'SELECT 1');
PREPARE stmt3 FROM @ddl3; EXECUTE stmt3; DEALLOCATE PREPARE stmt3;

INSERT INTO schema_version (version, description, applied_at)
VALUES ('V8', 'student.enroll_year + leave approval indexes', NOW())
ON DUPLICATE KEY UPDATE description = VALUES(description);
