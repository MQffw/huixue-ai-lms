package com.huixuetong.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 数据看板聚合查询。
 * 所有口径都基于「当前学期 + 排课结果」，week 统一按「学期第一周周一」折算。
 */
@Mapper
public interface StatsMapper {

    // ==================== 基础计数 ====================

    @Select("SELECT COUNT(*) FROM student")
    int countStudents();

    @Select("SELECT COUNT(*) FROM clazz")
    int countClazzes();

    @Select("SELECT COUNT(*) FROM emp WHERE role = 'TEACHER'")
    int countTeachers();

    @Select("SELECT COUNT(*) FROM course")
    int countCourses();

    /** 已排课的「班级 × 课程」组合数（只算学期内的课，排除历史遗留记录） */
    @Select("""
        SELECT COUNT(*) FROM (
            SELECT 1 FROM course_schedule s
            JOIN hxt_term t ON t.id = s.term_id
            WHERE (#{termId} IS NULL OR s.term_id = #{termId})
              AND s.class_date >= DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)
            GROUP BY s.clazz_id, s.course_id
        ) x
        """)
    int countScheduledPairs(@Param("termId") Integer termId);

    @Select("SELECT COUNT(*) FROM score")
    int countScores();

    @Select("SELECT COUNT(*) FROM score sc JOIN exam e ON e.id = sc.exam_id WHERE sc.score >= e.pass_score")
    int countPassScores();

    @Select("SELECT COUNT(DISTINCT student_id) FROM hxt_warning WHERE status = 0")
    int countWarningStudents();

    // ==================== 排课运行 ====================

    /** 每个班的周大节数（取该班最满的一周） */
    @Select("""
        SELECT c.name AS name, x.slots AS slots
        FROM clazz c
        JOIN (
            SELECT clazz_id, MAX(cnt) AS slots FROM (
                SELECT s.clazz_id,
                       FLOOR(DATEDIFF(s.class_date, DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)) / 7) AS w,
                       COUNT(*) AS cnt
                FROM course_schedule s
                JOIN hxt_term t ON t.id = s.term_id
                WHERE (#{termId} IS NULL OR s.term_id = #{termId})
                  AND s.class_date >= DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)
                GROUP BY s.clazz_id, w
            ) a GROUP BY clazz_id
        ) x ON x.clazz_id = c.id
        ORDER BY x.slots DESC
        """)
    List<Map<String, Object>> clazzWeeklySlots(@Param("termId") Integer termId);

    /** 按教学周统计开课次数（整学期排课节奏） */
    @Select("""
        SELECT FLOOR(DATEDIFF(s.class_date, DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)) / 7) + 1 AS week,
               COUNT(*) AS cnt
        FROM course_schedule s
        JOIN hxt_term t ON t.id = s.term_id
        WHERE (#{termId} IS NULL OR s.term_id = #{termId})
          AND s.class_date >= DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)
        GROUP BY week
        ORDER BY week
        """)
    List<Map<String, Object>> sessionsByWeek(@Param("termId") Integer termId);

    /** 星期 × 节次 的占用密度（同班同课同时间只算一次，避免单双周重复计数） */
    @Select("""
        SELECT WEEKDAY(s.class_date) AS day, HOUR(s.start_time) AS hour,
               COUNT(DISTINCT s.clazz_id, s.course_id, s.start_time) AS cnt
        FROM course_schedule s
        JOIN hxt_term t ON t.id = s.term_id
        WHERE (#{termId} IS NULL OR s.term_id = #{termId})
          AND s.class_date >= DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)
        GROUP BY day, hour
        """)
    List<Map<String, Object>> slotHeat(@Param("termId") Integer termId);

    /**
     * 每个「排课格子」（班级 × 课程 × 星期 × 节次）的周次区间与去重周数。
     * 口径必须落到格子：同一门课可能一格单周、一格双周，按课程聚合会被平均成全周。
     */
    @Select("""
        SELECT s.clazz_id AS clazz_id, s.course_id AS course_id,
               MIN(s.w) AS week_from, MAX(s.w) AS week_to,
               COUNT(DISTINCT s.w) AS week_cnt,
               COUNT(DISTINCT CASE WHEN MOD(s.w, 2) = 1 THEN s.w END) AS odd_weeks
        FROM (
            SELECT cs.clazz_id, cs.course_id, WEEKDAY(cs.class_date) AS day, cs.start_time,
                   FLOOR(DATEDIFF(cs.class_date, DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)) / 7) + 1 AS w
            FROM course_schedule cs
            JOIN hxt_term t ON t.id = cs.term_id
            WHERE (#{termId} IS NULL OR cs.term_id = #{termId})
              AND cs.class_date >= DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)
        ) s
        GROUP BY s.clazz_id, s.course_id, s.day, s.start_time
        """)
    List<Map<String, Object>> courseWeekSpan(@Param("termId") Integer termId);

    // ==================== 学业质量 ====================

    /** 分数段分布 */
    @Select("""
        SELECT CASE
                 WHEN score < 60 THEN '0-59'
                 WHEN score < 70 THEN '60-69'
                 WHEN score < 80 THEN '70-79'
                 WHEN score < 90 THEN '80-89'
                 ELSE '90-100'
               END AS band,
               COUNT(*) AS cnt
        FROM score
        GROUP BY band
        """)
    List<Map<String, Object>> scoreBands();

    /** 课程及格率（从低到高，看最需要关注的课） */
    @Select("""
        SELECT co.name AS name, COUNT(*) AS total,
               ROUND(SUM(CASE WHEN sc.score >= e.pass_score THEN 1 ELSE 0 END) / COUNT(*), 4) AS pass_rate
        FROM score sc
        JOIN exam e ON e.id = sc.exam_id
        JOIN course co ON co.id = e.course_id
        GROUP BY co.id, co.name
        ORDER BY pass_rate ASC, total DESC
        """)
    List<Map<String, Object>> coursePassRate();

    /** 班级平均分 */
    @Select("""
        SELECT c.name AS name, ROUND(AVG(sc.score), 1) AS avg_score
        FROM score sc
        JOIN exam e ON e.id = sc.exam_id
        JOIN clazz c ON c.id = e.clazz_id
        GROUP BY c.id, c.name
        ORDER BY avg_score DESC
        """)
    List<Map<String, Object>> clazzAvgScore();

    // ==================== 教学资源 ====================

    /** 班级人数 vs 固定教室容量（大班小教室一眼可见） */
    @Select("""
        SELECT c.name AS clazz, r.code AS room, r.capacity AS capacity,
               (SELECT COUNT(*) FROM student s WHERE s.clazz_id = c.id) AS students
        FROM clazz c
        LEFT JOIN hxt_room r ON r.id = c.room_id
        ORDER BY c.name
        """)
    List<Map<String, Object>> clazzSeatFit();

    /** 教室类型分布 */
    @Select("SELECT room_type AS type, COUNT(*) AS cnt FROM hxt_room WHERE status = 1 GROUP BY room_type")
    List<Map<String, Object>> roomTypes();

    // ==================== 平台使用 ====================

    /** 操作类型分布（按方法名归类） */
    @Select("""
        SELECT CASE
                 WHEN method_name IN ('add', 'save') THEN '新增/保存'
                 WHEN method_name = 'update' THEN '修改'
                 WHEN method_name IN ('delete', 'deleteByIds') THEN '删除'
                 WHEN method_name LIKE 'chat%' THEN 'AI 对话'
                 ELSE '其他'
               END AS type,
               COUNT(*) AS cnt
        FROM emp_log
        WHERE operate_time IS NOT NULL
        GROUP BY type
        ORDER BY cnt DESC
        """)
    List<Map<String, Object>> operationTypes();

    /** 活跃时段：星期 × 小时 */
    @Select("""
        SELECT WEEKDAY(operate_time) AS day, HOUR(operate_time) AS hour, COUNT(*) AS cnt
        FROM emp_log
        WHERE operate_time IS NOT NULL
        GROUP BY day, hour
        """)
    List<Map<String, Object>> activeHours();
}
