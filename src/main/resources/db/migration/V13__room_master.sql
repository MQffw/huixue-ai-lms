-- ============================================================
-- V13__room_master.sql
-- 目标库：MySQL 8.0
-- 内容：教室主数据（编号/楼栋/容量/类型），班级固定教室、排课记录改用教室实体
-- 依赖：V12 已执行
-- 幂等：建表 / 加列 / 建索引前都先查 information_schema，可重复执行
-- ============================================================

SET NAMES utf8mb4;

-- ------------------------------------------------------------
-- 1. 教室表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hxt_room (
  id          INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  code        VARCHAR(32)  NOT NULL COMMENT '教室编号，如 J10-101',
  building    VARCHAR(32)  NULL COMMENT '楼栋/位置，如 J10',
  capacity    SMALLINT     NOT NULL DEFAULT 60 COMMENT '座位数',
  room_type   TINYINT      NOT NULL DEFAULT 1 COMMENT '1普通 2机房 3实验室 4阶梯',
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1可用 0停用',
  remark      VARCHAR(100) NULL COMMENT '备注',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_room_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='教室';

-- 种子：把系统里已经在用的教室编号补齐（重复执行不产生重复行）
INSERT INTO hxt_room (code, building, capacity, room_type, status) VALUES
('J10-101', 'J10', 60, 1, 1),
('J10-102', 'J10', 60, 1, 1),
('J10-105', 'J10', 45, 1, 1),
('J10-108', 'J10', 45, 1, 1),
('J10-209', 'J10', 50, 1, 1),
('J10-210', 'J10', 50, 1, 1),
('J10-232', 'J10', 40, 1, 1),
('J10-325', 'J10', 40, 1, 1),
('J10-401', 'J10', 60, 2, 1),
('J10-402', 'J10', 60, 2, 1),
('J10-501', 'J10', 60, 2, 1),
('J10-502', 'J10', 60, 2, 1),
('J10-601', 'J10', 80, 4, 1),
('J10-701', 'J10', 80, 4, 1)
ON DUPLICATE KEY UPDATE code = VALUES(code);

-- ------------------------------------------------------------
-- 2. 班级固定教室（可空：行政班不一定有固定教室）
-- ------------------------------------------------------------
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'clazz' AND COLUMN_NAME = 'room_id');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE clazz ADD COLUMN room_id INT UNSIGNED NULL COMMENT ''固定教室'' AFTER room',
    'SELECT ''clazz.room_id 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 用现有 room 文本（如 210）回填到教室表
UPDATE clazz c
JOIN hxt_room r ON r.code = CONCAT('J10-', c.room)
SET c.room_id = r.id
WHERE c.room_id IS NULL AND c.room REGEXP '^[0-9]+$';

-- ------------------------------------------------------------
-- 3. 排课记录挂教室实体（保留 room 文本兼容旧查询）
-- ------------------------------------------------------------
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_schedule' AND COLUMN_NAME = 'room_id');
SET @sql := IF(@has_col = 0,
    'ALTER TABLE course_schedule ADD COLUMN room_id INT UNSIGNED NULL COMMENT ''教室'' AFTER room',
    'SELECT ''course_schedule.room_id 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_schedule' AND INDEX_NAME = 'idx_sched_room');
SET @sql := IF(@has_idx = 0,
    'ALTER TABLE course_schedule ADD KEY idx_sched_room (room_id, class_date, start_time)',
    'SELECT ''idx_sched_room 已存在'' AS note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 旧数据：把 room 文本能匹配上的回填 room_id
UPDATE course_schedule s
JOIN hxt_room r ON r.code = s.room
SET s.room_id = r.id
WHERE s.room_id IS NULL;

SELECT COUNT(*) AS room_cnt FROM hxt_room;
SELECT id, name, room, room_id FROM clazz ORDER BY id;
