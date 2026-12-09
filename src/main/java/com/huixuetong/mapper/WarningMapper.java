package com.huixuetong.mapper;

import com.huixuetong.pojo.HxtWarning;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 学业预警 + 扫描所需的聚合统计
 */
@Mapper
public interface WarningMapper {

    // ==================== 预警记录 ====================

    @Insert("""
        INSERT INTO hxt_warning (student_id, rule_id, level, title, detail, status, create_time)
        VALUES (#{studentId}, #{ruleId}, #{level}, #{title}, #{detail}, 0, NOW())
        """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(HxtWarning warning);

    /** 同学生同规则是否已有未处理预警（去重） */
    @Select("SELECT COUNT(*) FROM hxt_warning WHERE student_id = #{studentId} AND rule_id = #{ruleId} AND status = 0")
    int countOpen(@Param("studentId") Integer studentId, @Param("ruleId") Integer ruleId);

    @Select("""
        SELECT w.id, w.student_id, w.rule_id, w.level, w.title, w.detail, w.status,
               w.handle_emp_id, w.handle_time, w.handle_remark, w.create_time,
               s.name AS student_name, s.no AS student_no, s.clazz_id AS clazz_id,
               c.name AS clazz_name, r.rule_name AS rule_name, e.name AS handle_emp_name
        FROM hxt_warning w
        LEFT JOIN student s ON w.student_id = s.id
        LEFT JOIN clazz c ON s.clazz_id = c.id
        LEFT JOIN hxt_warning_rule r ON w.rule_id = r.id
        LEFT JOIN emp e ON w.handle_emp_id = e.id
        WHERE w.id = #{id}
        """)
    HxtWarning findById(@Param("id") Integer id);

    /** 学生本人预警 */
    @Select("""
        SELECT w.id, w.student_id, w.rule_id, w.level, w.title, w.detail, w.status,
               w.handle_emp_id, w.handle_time, w.handle_remark, w.create_time,
               r.rule_name AS rule_name
        FROM hxt_warning w
        LEFT JOIN hxt_warning_rule r ON w.rule_id = r.id
        WHERE w.student_id = #{studentId}
        ORDER BY w.id DESC
        """)
    List<HxtWarning> findByStudent(@Param("studentId") Integer studentId);

    /** 指定班级的预警（教师端，按状态筛选可选） */
    @Select("""
        <script>
        SELECT w.id, w.student_id, w.rule_id, w.level, w.title, w.detail, w.status,
               w.handle_emp_id, w.handle_time, w.handle_remark, w.create_time,
               s.name AS student_name, s.no AS student_no, s.clazz_id AS clazz_id,
               c.name AS clazz_name, r.rule_name AS rule_name, e.name AS handle_emp_name
        FROM hxt_warning w
        LEFT JOIN student s ON w.student_id = s.id
        LEFT JOIN clazz c ON s.clazz_id = c.id
        LEFT JOIN hxt_warning_rule r ON w.rule_id = r.id
        LEFT JOIN emp e ON w.handle_emp_id = e.id
        <where>
            <if test="clazzIds != null">
                AND s.clazz_id IN
                <foreach collection="clazzIds" item="cid" open="(" separator="," close=")">#{cid}</foreach>
            </if>
            <if test="status != null">AND w.status = #{status}</if>
        </where>
        ORDER BY w.id DESC
        </script>
        """)
    List<HxtWarning> findPage(@Param("clazzIds") List<Integer> clazzIds,
                              @Param("status") Integer status);

    /** 处理预警 */
    @Update("""
        UPDATE hxt_warning
        SET status = #{status}, handle_emp_id = #{empId}, handle_time = NOW(), handle_remark = #{remark}
        WHERE id = #{id}
        """)
    int handle(@Param("id") Integer id, @Param("status") Integer status,
               @Param("empId") Integer empId, @Param("remark") String remark);

    // ==================== 扫描聚合 ====================

    /** 旷课次数（status=5） */
    @Select("SELECT student_id AS studentId, COUNT(*) AS cnt FROM attendance WHERE status = 5 GROUP BY student_id")
    List<Map<String, Object>> countAbsent();

    /** 出勤率：正常(1) / 全部 */
    @Select("""
        SELECT student_id AS studentId,
               SUM(CASE WHEN status = 1 THEN 1 ELSE 0 END) AS normalCnt,
               COUNT(*) AS total
        FROM attendance GROUP BY student_id
        """)
    List<Map<String, Object>> attendanceRate();

    /** 平均分 + 不及格科目数 */
    @Select("""
        SELECT sc.student_id AS studentId,
               AVG(sc.score) AS avgScore,
               SUM(CASE WHEN sc.score < e.pass_score THEN 1 ELSE 0 END) AS failCnt
        FROM score sc
        LEFT JOIN exam e ON sc.exam_id = e.id
        GROUP BY sc.student_id
        """)
    List<Map<String, Object>> scoreStat();
}
