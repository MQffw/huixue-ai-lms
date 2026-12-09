-- ============================================================
-- V6__leave_two_level.sql
-- 两级请假审批 + 学生门户所需字段
--
-- 规则：总天数 <= 3 → 班主任一级终审；
--       总天数 > 3  → 班主任通过后转学工主管（emp.job=3）二级终审
-- ============================================================

SET NAMES utf8mb4;

-- 1. 请假单：当前审批级 + 总天数
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_leave' AND COLUMN_NAME = 'current_level');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE hxt_leave ADD COLUMN current_level TINYINT NOT NULL DEFAULT 1 COMMENT ''当前待审级别：1 班主任 2 学工主管 0 已结束'' AFTER status',
    'SELECT ''current_level 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_leave' AND COLUMN_NAME = 'total_days');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE hxt_leave ADD COLUMN total_days DECIMAL(4,1) NOT NULL DEFAULT 0 COMMENT ''请假总天数'' AFTER end_time',
    'SELECT ''total_days 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. 审批流水（支持 N 级，含驳回留痕）
CREATE TABLE IF NOT EXISTS hxt_leave_approval (
    id               INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    leave_id         INT UNSIGNED NOT NULL,
    level            TINYINT      NOT NULL COMMENT '1 班主任 2 学工主管',
    approver_emp_id  INT UNSIGNED NOT NULL,
    action           TINYINT      NOT NULL COMMENT '1通过 2驳回',
    remark           VARCHAR(255) NULL,
    approve_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_leave (leave_id),
    KEY idx_approver (approver_emp_id, action)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='请假审批流水';

INSERT INTO schema_version (version, description)
VALUES ('V6', 'leave_two_level: hxt_leave 加 current_level/total_days，新增 hxt_leave_approval')
ON DUPLICATE KEY UPDATE description = VALUES(description);

-- ------------------------------------------------------------
-- 3. 数据修复：student.clazz_id 指向已不存在班级的孤儿记录
--    （V2 只清理了 attendance 孤儿，student 仍残留 clazz_id=1）
-- ------------------------------------------------------------
UPDATE student s
LEFT JOIN clazz c ON s.clazz_id = c.id
SET s.clazz_id = (SELECT MIN(id) FROM clazz)
WHERE c.id IS NULL;
