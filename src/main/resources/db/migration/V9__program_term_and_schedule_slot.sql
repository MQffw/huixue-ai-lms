-- ============================================================
-- V9__program_term_and_schedule_slot.sql
-- 目标库：MySQL 8.0
-- 内容：学期、培养方案、方案课程、课程负责人、排课时段唯一约束
-- 依赖：V3–V8 已执行
-- 幂等：所有 ADD COLUMN / ADD KEY 前先查 information_schema，可重复执行
-- ============================================================

SET NAMES utf8mb4;

-- ------------------------------------------------------------
-- 1. 学期字典
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hxt_term (
  id          INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  name        VARCHAR(20) NOT NULL COMMENT '如 2025-2026-1',
  begin_date  DATE NOT NULL,
  end_date    DATE NOT NULL,
  weeks       TINYINT NOT NULL DEFAULT 18 COMMENT '教学周数',
  is_current  TINYINT NOT NULL DEFAULT 0 COMMENT '1=当前学期',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_term_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='学期';

-- 种子：覆盖 2025–2027，按当天日期自动标记当前学期（重复执行不产生重复行）
INSERT INTO hxt_term (name, begin_date, end_date, weeks, is_current) VALUES
('2025-2026-1', '2025-09-01', '2026-01-18', 18, 0),
('2025-2026-2', '2026-02-23', '2026-07-12', 18, 0),
('2026-2027-1', '2026-09-01', '2027-01-17', 18, 0),
('2026-2027-2', '2027-02-22', '2027-07-11', 18, 0)
ON DUPLICATE KEY UPDATE name = VALUES(name);

UPDATE hxt_term SET is_current = CASE WHEN CURDATE() BETWEEN begin_date AND end_date THEN 1 ELSE 0 END;

-- ------------------------------------------------------------
-- 2. 培养方案（按「专业 + 年级」，不按班）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hxt_program (
  id           INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  name         VARCHAR(100) NOT NULL COMMENT '如 计算机科学与技术2023级培养方案',
  major        VARCHAR(50)  NOT NULL COMMENT '专业',
  grade        SMALLINT UNSIGNED NOT NULL COMMENT '年级（入学年）',
  term_count   TINYINT NOT NULL DEFAULT 8 COMMENT '学制学期数',
  total_credit DECIMAL(5,1) NOT NULL DEFAULT 0,
  status       TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  version      SMALLINT NOT NULL DEFAULT 1 COMMENT '方案版本，修订时 +1',
  create_time  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_major_grade_version (major, grade, version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='培养方案';

-- ------------------------------------------------------------
-- 3. 方案课程（学期维度的落点）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hxt_program_course (
  id           INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  program_id   INT UNSIGNED NOT NULL,
  course_id    INT UNSIGNED NOT NULL,
  term_no      TINYINT NOT NULL COMMENT '建议修读学期 1..8',
  course_type  TINYINT NOT NULL DEFAULT 1 COMMENT '1必修 2选修 3实践',
  credit       DECIMAL(4,1) NOT NULL DEFAULT 0,
  hours        INT NOT NULL DEFAULT 0,
  weekly_slots TINYINT NOT NULL DEFAULT 1 COMMENT '每周占几个大节，教务填写',
  create_time  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_program_course (program_id, course_id),
  KEY idx_program_term (program_id, term_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='培养方案课程';

-- ------------------------------------------------------------
-- 4. clazz：绑定方案 + 当前学期进度
-- ------------------------------------------------------------
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'clazz' AND COLUMN_NAME = 'program_id');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE clazz ADD COLUMN program_id INT UNSIGNED NULL COMMENT ''所属培养方案''',
    'SELECT ''clazz.program_id 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'clazz' AND COLUMN_NAME = 'current_term_no');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE clazz ADD COLUMN current_term_no TINYINT NOT NULL DEFAULT 1 COMMENT ''当前读到第几学期''',
    'SELECT ''clazz.current_term_no 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'clazz' AND INDEX_NAME = 'idx_clazz_program');
SET @sql := IF(@has_idx = 0,
    'ALTER TABLE clazz ADD KEY idx_clazz_program (program_id)',
    'SELECT ''idx_clazz_program 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 5. course：课程负责人（1:N，一门课一位负责人，一位教师可负责多门）
-- ------------------------------------------------------------
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course' AND COLUMN_NAME = 'teacher_id');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE course ADD COLUMN teacher_id INT UNSIGNED NULL COMMENT ''课程负责人''',
    'SELECT ''course.teacher_id 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course' AND INDEX_NAME = 'idx_course_teacher');
SET @sql := IF(@has_idx = 0,
    'ALTER TABLE course ADD KEY idx_course_teacher (teacher_id)',
    'SELECT ''idx_course_teacher 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 6. course_schedule：学期 + 时段唯一
--    uk_clazz_slot 是「同班同一时段只能一门课」的数据库级兜底，
--    不含 course_id，否则同班同时段能塞两门不同的课。
-- ------------------------------------------------------------
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_schedule' AND COLUMN_NAME = 'term_id');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE course_schedule ADD COLUMN term_id INT UNSIGNED NULL COMMENT ''所属学期''',
    'SELECT ''course_schedule.term_id 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 先清掉同班同日期同开始的重复排课（保留 id 最小的一条），否则加唯一键会失败
DELETE cs FROM course_schedule cs
JOIN course_schedule keep
  ON cs.clazz_id = keep.clazz_id
 AND cs.class_date = keep.class_date
 AND cs.start_time = keep.start_time
 AND cs.id > keep.id;

SET @has_idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_schedule' AND INDEX_NAME = 'uk_clazz_slot');
SET @sql := IF(@has_idx = 0,
    'ALTER TABLE course_schedule ADD UNIQUE KEY uk_clazz_slot (clazz_id, class_date, start_time)',
    'SELECT ''uk_clazz_slot 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_schedule' AND INDEX_NAME = 'idx_teacher_slot');
SET @sql := IF(@has_idx = 0,
    'ALTER TABLE course_schedule ADD KEY idx_teacher_slot (teacher_id, class_date, start_time)',
    'SELECT ''idx_teacher_slot 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_schedule' AND INDEX_NAME = 'idx_room_slot');
SET @sql := IF(@has_idx = 0,
    'ALTER TABLE course_schedule ADD KEY idx_room_slot (room, class_date, start_time)',
    'SELECT ''idx_room_slot 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 7. 回填
-- 7.1 每个学科生成一份示例方案（major = '学科N'，grade 取该学科班级最早开班年）
--     注意：这是让系统先跑起来的占位数据，正式专业名称请在「培养方案」页改。
-- ------------------------------------------------------------
INSERT INTO hxt_program (name, major, grade, term_count)
SELECT CONCAT('学科', c.subject, CAST(MIN(YEAR(c.begin_date)) AS CHAR), '级培养方案'),
       CONCAT('学科', c.subject),
       MIN(YEAR(c.begin_date)),
       8
FROM clazz c
WHERE c.program_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM hxt_program p WHERE p.major = CONCAT('学科', c.subject))
GROUP BY c.subject;

-- 7.2 班级绑定对应方案
UPDATE clazz c
JOIN hxt_program p ON p.major = CONCAT('学科', c.subject) AND p.version = 1
SET c.program_id = p.id
WHERE c.program_id IS NULL;

-- 7.3 方案课程示例回填：该学科下的课程全部挂到第 1 学期，每周 1 个大节
--     正式使用时按真实教学计划在页面调整学期与周大节
INSERT INTO hxt_program_course (program_id, course_id, term_no, course_type, credit, hours, weekly_slots)
SELECT p.id, co.id, 1, 1, ROUND(co.hours / 16, 1), co.hours, 1
FROM course co
JOIN hxt_program p ON p.major = CONCAT('学科', co.subject) AND p.version = 1
WHERE NOT EXISTS (
    SELECT 1 FROM hxt_program_course pc WHERE pc.program_id = p.id AND pc.course_id = co.id
);

-- 7.4 课程负责人回填：取该课排课中出现次数最多的教师
UPDATE course co
JOIN (
    SELECT course_id, teacher_id, COUNT(*) AS c
    FROM course_schedule
    GROUP BY course_id, teacher_id
) t ON t.course_id = co.id
SET co.teacher_id = t.teacher_id
WHERE co.teacher_id IS NULL
  AND t.c = (SELECT MAX(c2) FROM (
        SELECT COUNT(*) AS c2 FROM course_schedule s2
        WHERE s2.course_id = co.id GROUP BY s2.teacher_id
      ) x);

-- 7.5 排课挂当前学期
UPDATE course_schedule
SET term_id = (SELECT id FROM (SELECT id FROM hxt_term WHERE is_current = 1 LIMIT 1) t)
WHERE term_id IS NULL;
