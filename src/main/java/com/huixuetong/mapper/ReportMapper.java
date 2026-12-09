package com.huixuetong.mapper;

import com.huixuetong.pojo.HxtReport;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

/**
 * 学情分析报告：持久化 + 生成所需的数据聚合
 */
@Mapper
public interface ReportMapper {

    // ==================== 报告记录 ====================

    @Insert("""
        INSERT INTO hxt_report (report_type, target_id, title, content, params_json, generated_by, create_time)
        VALUES (#{reportType}, #{targetId}, #{title}, #{content}, #{paramsJson}, #{generatedBy}, NOW())
        """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(HxtReport report);

    @Select("""
        SELECT r.*, e.name AS generator_name
        FROM hxt_report r
        LEFT JOIN emp e ON r.generated_by = e.id
        WHERE r.id = #{id}
        """)
    HxtReport findById(@Param("id") Integer id);

    @Select("""
        <script>
        SELECT r.*, e.name AS generator_name
        FROM hxt_report r
        LEFT JOIN emp e ON r.generated_by = e.id
        <where>
            <if test="reportType != null">AND r.report_type = #{reportType}</if>
            <if test="targetId != null">AND r.target_id = #{targetId}</if>
        </where>
        ORDER BY r.id DESC
        LIMIT 100
        </script>
        """)
    List<HxtReport> list(@Param("reportType") Integer reportType, @Param("targetId") Integer targetId);

    // ==================== 数据聚合 ====================

    /** 班级报告：每生平均分/不及格科目数/旷课数/未处理预警数 */
    @Select("""
        SELECT s.id, s.name, s.no,
               ROUND((SELECT AVG(sc.score) FROM score sc WHERE sc.student_id = s.id), 1) AS avgScore,
               (SELECT COUNT(*) FROM score sc JOIN exam e ON sc.exam_id = e.id
                 WHERE sc.student_id = s.id AND sc.score < e.pass_score) AS failCnt,
               (SELECT COUNT(*) FROM attendance a WHERE a.student_id = s.id AND a.status = 5) AS absentCnt,
               (SELECT COUNT(*) FROM hxt_warning w WHERE w.student_id = s.id AND w.status = 0) AS warnCnt
        FROM student s
        WHERE s.clazz_id = #{clazzId}
        ORDER BY s.no
        """)
    List<Map<String, Object>> clazzReportData(@Param("clazzId") Integer clazzId);

    /** 课程报告：该课程各考试的成绩统计 */
    @Select("""
        SELECT e.id, e.name AS examName, e.exam_date AS examDate,
               COUNT(sc.id) AS cnt, ROUND(AVG(sc.score), 1) AS avgScore,
               MIN(sc.score) AS minScore, MAX(sc.score) AS maxScore
        FROM exam e
        LEFT JOIN score sc ON sc.exam_id = e.id
        WHERE e.course_id = #{courseId}
        GROUP BY e.id, e.name, e.exam_date
        ORDER BY e.exam_date
        """)
    List<Map<String, Object>> courseReportData(@Param("courseId") Integer courseId);

    /** 个人报告：成绩明细 */
    @Select("""
        SELECT sc.score, e.name AS examName, e.exam_date AS examDate
        FROM score sc LEFT JOIN exam e ON sc.exam_id = e.id
        WHERE sc.student_id = #{studentId}
        ORDER BY e.exam_date
        """)
    List<Map<String, Object>> studentScores(@Param("studentId") Integer studentId);

    /** 个人报告：考勤明细 */
    @Select("""
        SELECT a.attend_date AS attendDate, a.status, a.remark
        FROM attendance a WHERE a.student_id = #{studentId}
        ORDER BY a.attend_date
        """)
    List<Map<String, Object>> studentAttendance(@Param("studentId") Integer studentId);

    /** 个人报告：预警 */
    @Select("""
        SELECT w.title, w.detail, w.status, w.create_time AS createTime
        FROM hxt_warning w WHERE w.student_id = #{studentId}
        ORDER BY w.id DESC
        """)
    List<Map<String, Object>> studentWarnings(@Param("studentId") Integer studentId);
}
