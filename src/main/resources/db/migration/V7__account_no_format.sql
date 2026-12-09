-- ============================================================
-- V7__account_no_format.sql
-- 账号编号统一为：4 位年份 + 1 位身份码 + 5 位顺序号（共 10 位）
--
-- 身份分辨码：
--   1 = 学生（student.no）
--   2 = 教师（emp.emp_no, role=TEACHER）
--   3 = 管理员（emp.emp_no, role=ADMIN）
--
-- 示例：2026 1 00001 → 学生 2026100001
--       2026 2 00002 → 教师 2026200002
--       2026 3 00001 → 管理员 2026300001
-- ============================================================

SET NAMES utf8mb4;

-- ------------------------------------------------------------
-- 1. emp：按角色分区重排工号
--    教师从 00001 起、管理员从 00001 起
-- ------------------------------------------------------------
WITH ranked AS (
    SELECT id, role, ROW_NUMBER() OVER (PARTITION BY role ORDER BY id) AS rn
    FROM emp
)
UPDATE emp e
JOIN ranked r ON e.id = r.id
SET e.emp_no = CONCAT('2026', CASE WHEN r.role = 'ADMIN' THEN '3' ELSE '2' END, LPAD(r.rn, 5, '0'));

-- ------------------------------------------------------------
-- 2. student：按 id 顺序重排学号（身份码 1）
-- ------------------------------------------------------------
WITH ranked AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY id) AS rn
    FROM student
)
UPDATE student s
JOIN ranked r ON s.id = r.id
SET s.no = CONCAT('2026', '1', LPAD(r.rn, 5, '0'));

-- ------------------------------------------------------------
-- 3. 记账
-- ------------------------------------------------------------
INSERT INTO schema_version (version, description)
VALUES ('V7', 'account_no_format: 统一为 年份+身份码+5位序号（1学生/2教师/3管理员）')
ON DUPLICATE KEY UPDATE description = VALUES(description);
