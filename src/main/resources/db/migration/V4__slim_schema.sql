-- ============================================================
-- V4__slim_schema.sql
-- 目标库：MySQL 8.0（127.0.0.1:3307 / huixuetong）
--
-- 目的：把原 HR/招生系统遗留的字段删掉，收敛到「教务管理智能体系统」，
--       并统一命名、类型、字符集。
--
-- 执行前备份：backup/huixuetong_before_V4_<时间戳>.sql
--
-- 主要变更：
--   1. emp：新增 emp_no（工号，10 位数字/1 开头，与学号同长度但前缀不同）
--           删除 username / salary / image / entry_date
--   2. student：删除 id_card / address / is_college / degree / graduation_date
--   3. score.rank → exam_rank（规避 MySQL 8 保留字）
--   4. hxt_user_ai_profile.last_active_at：varchar → datetime
--   5. 所有 timestamp 列统一为 datetime
--   6. 全库字符集统一 utf8mb4 / utf8mb4_general_ci
-- ============================================================

SET NAMES utf8mb4;

-- ------------------------------------------------------------
-- 1. emp：工号替换 username，并删掉与教务无关的列
-- ------------------------------------------------------------
-- 1.1 先加工号列（幂等：已存在则跳过）
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emp' AND COLUMN_NAME = 'emp_no');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE emp ADD COLUMN emp_no CHAR(10) NULL COMMENT ''工号（10位数字，1 开头）'' AFTER id',
    'SELECT ''emp.emp_no 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 1.2 回填工号：1 + 9 位补零 id，例如 id=1 → 1000000001（学号是 20 开头，天然区分）
UPDATE emp SET emp_no = CONCAT('1', LPAD(id, 9, '0')) WHERE emp_no IS NULL OR emp_no = '';

ALTER TABLE emp MODIFY COLUMN emp_no CHAR(10) NOT NULL COMMENT '工号（10位数字，1 开头）';

SET @has_idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emp' AND INDEX_NAME = 'uk_emp_no');
SET @sql := IF(@has_idx = 0,
    'ALTER TABLE emp ADD UNIQUE KEY uk_emp_no (emp_no)',
    'SELECT ''uk_emp_no 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 1.3 删除 username（其唯一索引随列一起消失）、薪资、头像、入职日期
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emp' AND COLUMN_NAME = 'username');
SET @sql := IF(@has_col > 0, 'ALTER TABLE emp DROP COLUMN username', 'SELECT ''emp.username 已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emp' AND COLUMN_NAME = 'salary');
SET @sql := IF(@has_col > 0,
    'ALTER TABLE emp DROP COLUMN salary, DROP COLUMN image, DROP COLUMN entry_date',
    'SELECT ''emp.salary/image/entry_date 已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 1.4 姓名放宽（复姓/少数民族姓名）、手机号类型与 student 对齐
ALTER TABLE emp
    MODIFY COLUMN name  VARCHAR(50) NOT NULL COMMENT '姓名',
    MODIFY COLUMN phone VARCHAR(11) NOT NULL COMMENT '手机号';

-- ------------------------------------------------------------
-- 2. student：删除招生/就业遗留字段
--    id_card 的唯一索引随列一起消失
-- ------------------------------------------------------------
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student' AND COLUMN_NAME = 'id_card');
SET @sql := IF(@has_col > 0,
    'ALTER TABLE student DROP COLUMN id_card, DROP COLUMN address, DROP COLUMN is_college, DROP COLUMN degree, DROP COLUMN graduation_date',
    'SELECT ''student 招生字段已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

ALTER TABLE student
    MODIFY COLUMN name  VARCHAR(50) NOT NULL COMMENT '姓名',
    MODIFY COLUMN phone VARCHAR(11) NOT NULL COMMENT '手机号';

-- ------------------------------------------------------------
-- 3. score.rank → exam_rank（rank 是 MySQL 8 保留字）
-- ------------------------------------------------------------
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'score' AND COLUMN_NAME = 'rank');
SET @sql := IF(@has_col > 0,
    'ALTER TABLE score CHANGE COLUMN `rank` exam_rank INT UNSIGNED NULL COMMENT ''考试内排名''',
    'SELECT ''score.exam_rank 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 4. hxt_user_ai_profile.last_active_at：varchar → datetime
--    历史值是 Date.toString() 的英文格式，无法解析，直接清空
-- ------------------------------------------------------------
SET @col_type := (SELECT DATA_TYPE FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hxt_user_ai_profile' AND COLUMN_NAME = 'last_active_at');
SET @sql := IF(@col_type = 'varchar',
    'UPDATE hxt_user_ai_profile SET last_active_at = NULL',
    'SELECT ''last_active_at 已是 datetime'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF(@col_type = 'varchar',
    'ALTER TABLE hxt_user_ai_profile MODIFY COLUMN last_active_at DATETIME NULL COMMENT ''最近活跃时间''',
    'SELECT ''last_active_at 无需转换'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 5. 时间列统一：timestamp → datetime
--    （本库 timestamp 列均无 ON UPDATE，转换不改变语义；2038 问题也一并规避）
-- ------------------------------------------------------------
ALTER TABLE attendance           MODIFY COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE course               MODIFY COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE course_schedule      MODIFY COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE exam                 MODIFY COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE notice               MODIFY COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE score                MODIFY COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE hxt_ai_trace         MODIFY COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE hxt_knowledge_chunk  MODIFY COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE hxt_knowledge_doc    MODIFY COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE hxt_token_usage      MODIFY COLUMN record_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE hxt_tool_call_log    MODIFY COLUMN call_time   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE hxt_user_ai_profile  MODIFY COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE hxt_user_ai_profile  MODIFY COLUMN update_time DATETIME NULL;
ALTER TABLE schema_version       MODIFY COLUMN applied_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;

-- ------------------------------------------------------------
-- 6. 字符集统一：utf8mb4 / utf8mb4_general_ci
--    （V3 新建的 hxt_* 是 general_ci，旧表是 0900_ai_ci，统一到前者）
-- ------------------------------------------------------------
ALTER TABLE attendance           CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE clazz                CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE course               CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE course_schedule      CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE emp                  CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE emp_log              CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE exam                 CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_ai_chat_record   CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_ai_trace         CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_evaluation       CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_knowledge_chunk  CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_knowledge_doc    CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_leave            CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_message          CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_report           CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_token_usage      CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_tool_call_log    CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_user_ai_profile  CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_warning          CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE hxt_warning_rule     CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE notice               CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE schema_version       CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE score                CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE student              CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

-- ------------------------------------------------------------
-- 记账
-- ------------------------------------------------------------
INSERT INTO schema_version (version, description)
VALUES ('V4', 'slim_schema: emp_no 替代 username，删 emp 薪资/头像/入职日期，删 student 招生字段，score.rank→exam_rank，last_active_at 改 datetime，时间列与字符集统一')
ON DUPLICATE KEY UPDATE description = VALUES(description);
