-- ============================================================
-- V3__drop_and_restructure.sql
-- 目标库：MySQL 8.0（127.0.0.1:3307 / huixuetong）
-- 对应《慧学通教务管理智能体系统最终实施方案》第 1、2 节
--
-- 执行前备份：backup/huixuetong_before_V3_<时间戳>.sql
-- 幂等说明：
--   * 删表用 DROP TABLE IF EXISTS
--   * 删列/删索引前先查 information_schema，已删则跳过（可重复执行）
--   * dept 外键名称各环境不同，先用动态 SQL 查再 DROP
-- ============================================================

SET NAMES utf8mb4;

-- ------------------------------------------------------------
-- 0. 先摘掉 emp.dept_id 上的外键（如果有），否则 dept 删不掉
-- ------------------------------------------------------------
SET @fk_emp_dept := (
    SELECT CONSTRAINT_NAME FROM information_schema.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'emp'
      AND COLUMN_NAME = 'dept_id'
      AND REFERENCED_TABLE_NAME = 'dept'
    LIMIT 1
);
SET @sql := IF(@fk_emp_dept IS NULL,
    'SELECT ''emp.dept_id 无外键，跳过'' AS note',
    CONCAT('ALTER TABLE emp DROP FOREIGN KEY `', @fk_emp_dept, '`'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 1. 删除清单：结构图之外的模块（1.1）
-- ------------------------------------------------------------
SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS employment;
DROP TABLE IF EXISTS payment;
DROP TABLE IF EXISTS violation_log;
DROP TABLE IF EXISTS emp_expr;
DROP TABLE IF EXISTS dept;
SET FOREIGN_KEY_CHECKS = 1;

-- ------------------------------------------------------------
-- 2.1 emp：去部门字段、密码列扩容、加锁定字段
--     role / status 已由 V2 建好，此处不重复 ADD
-- ------------------------------------------------------------
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emp' AND COLUMN_NAME = 'dept_id');
SET @sql := IF(@has_col > 0, 'ALTER TABLE emp DROP COLUMN dept_id', 'SELECT ''emp.dept_id 已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

ALTER TABLE emp
    MODIFY COLUMN password VARCHAR(100) NOT NULL COMMENT 'BCrypt 密文';

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emp' AND COLUMN_NAME = 'login_fail_count');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE emp ADD COLUMN login_fail_count INT NOT NULL DEFAULT 0 COMMENT ''连续登录失败次数''',
    'SELECT ''emp.login_fail_count 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emp' AND COLUMN_NAME = 'locked_until');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE emp ADD COLUMN locked_until DATETIME NULL COMMENT ''锁定截止时间''',
    'SELECT ''emp.locked_until 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 2.2 student：登录账号复用学号 no，删掉 V2 加的 username 列；
--     违纪字段随 violation_log 模块一起下线
-- ------------------------------------------------------------
SET @has_idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student' AND INDEX_NAME = 'uk_student_username');
SET @sql := IF(@has_idx > 0, 'ALTER TABLE student DROP INDEX uk_student_username', 'SELECT ''uk_student_username 已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student' AND COLUMN_NAME = 'username');
SET @sql := IF(@has_col > 0, 'ALTER TABLE student DROP COLUMN username', 'SELECT ''student.username 已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student' AND COLUMN_NAME = 'violation_count');
SET @sql := IF(@has_col > 0,
    'ALTER TABLE student DROP COLUMN violation_count, DROP COLUMN violation_score',
    'SELECT ''student.violation_* 已删除'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student' AND COLUMN_NAME = 'login_fail_count');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE student ADD COLUMN login_fail_count INT NOT NULL DEFAULT 0 COMMENT ''连续登录失败次数''',
    'SELECT ''student.login_fail_count 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student' AND COLUMN_NAME = 'locked_until');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE student ADD COLUMN locked_until DATETIME NULL COMMENT ''锁定截止时间''',
    'SELECT ''student.locked_until 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 2.3 新表：请假 / 教学评价 / 学情分析报告
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hxt_leave (
    id             INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    student_id     INT UNSIGNED NOT NULL,
    leave_type     TINYINT      NOT NULL COMMENT '1事假 2病假 3其他',
    start_time     DATETIME     NOT NULL,
    end_time       DATETIME     NOT NULL,
    reason         VARCHAR(255) NOT NULL,
    status         TINYINT      NOT NULL DEFAULT 0 COMMENT '0待审 1通过 2驳回',
    approver_emp_id INT UNSIGNED NULL,
    approve_time   DATETIME     NULL,
    approve_remark VARCHAR(255) NULL,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_student (student_id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='请假申请';

CREATE TABLE IF NOT EXISTS hxt_evaluation (
    id          INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    student_id  INT UNSIGNED NOT NULL,
    clazz_id    INT UNSIGNED NULL,
    course_id   INT UNSIGNED NULL,
    teacher_id  INT UNSIGNED NULL,
    eval_type   TINYINT      NOT NULL COMMENT '1课程评价 2教师评价',
    term        VARCHAR(20)  NULL,
    dim1        TINYINT      NOT NULL DEFAULT 5 COMMENT '1-5星',
    dim2        TINYINT      NOT NULL DEFAULT 5,
    dim3        TINYINT      NOT NULL DEFAULT 5,
    dim4        TINYINT      NOT NULL DEFAULT 5,
    dim5        TINYINT      NOT NULL DEFAULT 5,
    comment     VARCHAR(500) NULL,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_eval (student_id, eval_type, course_id, teacher_id, term),
    KEY idx_teacher (teacher_id),
    KEY idx_course (course_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='教学评价';
-- 维度语义：
--   课程评价: dim1教学内容 dim2教学方法 dim3课程安排 dim4教学效果 dim5总体满意度
--   教师评价: dim1教学态度 dim2教学能力 dim3课堂互动 dim4作业反馈 dim5总体满意度

CREATE TABLE IF NOT EXISTS hxt_report (
    id           INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    report_type  TINYINT      NOT NULL COMMENT '1班级 2课程 3个人',
    target_id    INT UNSIGNED NOT NULL,
    title        VARCHAR(200) NOT NULL,
    content      TEXT         NOT NULL,
    params_json  VARCHAR(2000) NULL,
    generated_by INT UNSIGNED NULL,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_type_target (report_type, target_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='学情分析报告';

-- ------------------------------------------------------------
-- 2.4 预警三表：V2 建的结构与方案不一致且均为空表，统一按方案重建
--     （D1 确认：DROP 重建）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS hxt_warning;
DROP TABLE IF EXISTS hxt_warning_rule;
DROP TABLE IF EXISTS hxt_message;

CREATE TABLE hxt_warning_rule (
    id          INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    rule_code   VARCHAR(40)  NOT NULL UNIQUE,
    rule_name   VARCHAR(100) NOT NULL,
    metric      VARCHAR(40)  NOT NULL COMMENT 'attendance_absent / attendance_rate / score_fail / score_avg',
    operator    VARCHAR(10)  NOT NULL COMMENT '>= / < / <=',
    threshold   DECIMAL(6,2) NOT NULL,
    level       VARCHAR(10)  NOT NULL COMMENT 'WARN / DANGER',
    enabled     TINYINT      NOT NULL DEFAULT 1,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='学业预警规则';

CREATE TABLE hxt_warning (
    id            INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    student_id    INT UNSIGNED NOT NULL,
    rule_id       INT UNSIGNED NOT NULL,
    level         VARCHAR(10)  NOT NULL,
    title         VARCHAR(200) NOT NULL,
    detail        VARCHAR(500) NULL,
    status        TINYINT      NOT NULL DEFAULT 0 COMMENT '0未处理 1已处理 2已忽略',
    handle_emp_id INT UNSIGNED NULL,
    handle_time   DATETIME     NULL,
    handle_remark VARCHAR(255) NULL,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_student (student_id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='学业预警';

CREATE TABLE hxt_message (
    id            INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    receiver_id   INT UNSIGNED NOT NULL,
    receiver_type TINYINT      NOT NULL COMMENT '1教师 2学生',
    title         VARCHAR(100) NOT NULL,
    content       VARCHAR(500) NULL,
    is_read       TINYINT      NOT NULL DEFAULT 0,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_receiver (receiver_type, receiver_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='站内信';

-- ------------------------------------------------------------
-- 2.5 预警规则种子数据（4 条）
-- ------------------------------------------------------------
INSERT INTO hxt_warning_rule (rule_code, rule_name, metric, operator, threshold, level, enabled) VALUES
('absent3', '缺勤次数过多', 'attendance_absent', '>=', 3,  'WARN',   1),
('fail2',   '不及格科目过多', 'score_fail',      '>=', 2,  'DANGER', 1),
('avg60',   '平均分偏低',     'score_avg',       '<',  60, 'WARN',   1),
('rate80',  '出勤率偏低',     'attendance_rate', '<',  80, 'WARN',   1);

-- ------------------------------------------------------------
-- 记账
-- ------------------------------------------------------------
INSERT INTO schema_version (version, description)
VALUES ('V3', 'drop_and_restructure: 删 employment/payment/violation_log/emp_expr/dept，emp/student 登录字段，hxt_leave/hxt_evaluation/hxt_report，预警三表重建')
ON DUPLICATE KEY UPDATE description = VALUES(description);
