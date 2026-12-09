-- ============================================================
-- 演示数据补齐：考勤 + 教学评价（一次性脚本，可重复执行）
-- 2026-12-04  幂等：考勤靠 uk_student_date 防重，评价靠 uk_eval + INSERT IGNORE
-- ============================================================

-- ---------- 1. 考勤：近 6 周工作日，约 86% 正常 ----------
-- 覆盖全部在读学生；状态分布：1 正常 / 2 迟到 / 3 早退 / 4 请假 / 5 旷课
INSERT INTO attendance (student_id, clazz_id, attend_date, status, remark, record_emp_id)
SELECT s.id, s.clazz_id, d.d,
       CASE
         WHEN r.r < 0.86 THEN 1
         WHEN r.r < 0.90 THEN 2
         WHEN r.r < 0.93 THEN 3
         WHEN r.r < 0.97 THEN 4
         ELSE 5
       END,
       CASE
         WHEN r.r >= 0.93 AND r.r < 0.97 THEN ELT(1 + FLOOR(RAND() * 2), '事假（已审批）', '病假（有假条）')
         WHEN r.r >= 0.97 THEN '未到校，已通知班主任'
         ELSE NULL
       END,
       c.master_id
FROM student s
JOIN clazz c ON c.id = s.clazz_id
JOIN (
  WITH RECURSIVE dates AS (
    SELECT DATE('2026-10-26') AS d
    UNION ALL SELECT d + INTERVAL 1 DAY FROM dates WHERE d < DATE('2026-12-03')
  )
  SELECT d FROM dates WHERE DAYOFWEEK(d) BETWEEN 2 AND 6
) d
JOIN (SELECT s2.id AS sid, RAND() AS r FROM student s2) r ON r.sid = s.id
WHERE s.status = 1
  AND NOT EXISTS (
    SELECT 1 FROM attendance a
    WHERE a.student_id = s.id AND a.attend_date = d.d
  );

-- ---------- 2. 教学评价：班级4学生 × 3门课（课程评价）+ × 2位教师（教师评价） ----------
-- dims 3~5 星，留言从话术池随机；term 与 /me/evaluable 口径一致（2026秋）
INSERT IGNORE INTO hxt_evaluation
  (student_id, clazz_id, course_id, teacher_id, eval_type, term, dim1, dim2, dim3, dim4, dim5, comment)
SELECT s.id, 4, cs.course_id, cs.teacher_id, 1, '2026秋',
       3 + FLOOR(RAND() * 3), 3 + FLOOR(RAND() * 3), 3 + FLOOR(RAND() * 3),
       3 + FLOOR(RAND() * 3), 3 + FLOOR(RAND() * 3),
       ELT(1 + FLOOR(RAND() * 5),
           '讲得很细，例子贴近实战，希望能多留练习时间。',
           '节奏稍快，但知识点讲解清楚，收获很大。',
           '课堂互动多，答疑及时，整体满意。',
           '内容充实，作业量适中，能跟上进度。',
           '希望增加案例演示，其他都不错。')
FROM student s
JOIN (SELECT DISTINCT course_id, teacher_id FROM course_schedule WHERE clazz_id = 4) cs
WHERE s.clazz_id = 4 AND s.status = 1;

INSERT IGNORE INTO hxt_evaluation
  (student_id, clazz_id, course_id, teacher_id, eval_type, term, dim1, dim2, dim3, dim4, dim5, comment)
SELECT s.id, 4, NULL, t.teacher_id, 2, '2026秋',
       3 + FLOOR(RAND() * 3), 3 + FLOOR(RAND() * 3), 3 + FLOOR(RAND() * 3),
       3 + FLOOR(RAND() * 3), 3 + FLOOR(RAND() * 3),
       ELT(1 + FLOOR(RAND() * 5),
           '老师负责耐心，课后问题都会认真解答。',
           '讲课有激情，善于用类比讲难点。',
           '批改作业很仔细，反馈具体。',
           '风格沉稳，板书清晰，值得点赞。',
           '希望多组织一些课堂讨论。')
FROM student s
JOIN (SELECT DISTINCT teacher_id FROM course_schedule WHERE clazz_id = 4) t
WHERE s.clazz_id = 4 AND s.status = 1;

-- ---------- 3. 核对 ----------
SELECT 'attendance' AS tbl, COUNT(*) AS total,
       SUM(status = 1) AS normal, SUM(status = 2) AS late, SUM(status = 3) AS early,
       SUM(status = 4) AS leave_cnt, SUM(status = 5) AS absent
FROM attendance;
SELECT 'evaluation' AS tbl, COUNT(*) AS total, eval_type, COUNT(DISTINCT student_id) AS students
FROM hxt_evaluation GROUP BY eval_type;
