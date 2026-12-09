package com.huixuetong.mapper;

import com.huixuetong.pojo.Evaluation;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

@Mapper
public interface EvaluationMapper {

    String BASE_SELECT = """
        SELECT ev.*, co.name AS course_name, e.name AS teacher_name, s.name AS student_name
        FROM hxt_evaluation ev
        LEFT JOIN course co ON ev.course_id = co.id
        LEFT JOIN emp e ON ev.teacher_id = e.id
        LEFT JOIN student s ON ev.student_id = s.id
        """;

    /** 同一学生对同一对象同一学期重复提交时覆盖分数 */
    @Insert("""
        INSERT INTO hxt_evaluation (student_id, clazz_id, course_id, teacher_id, eval_type, term,
                                    dim1, dim2, dim3, dim4, dim5, comment, create_time)
        VALUES (#{studentId}, #{clazzId}, #{courseId}, #{teacherId}, #{evalType}, #{term},
                #{dim1}, #{dim2}, #{dim3}, #{dim4}, #{dim5}, #{comment}, NOW())
        ON DUPLICATE KEY UPDATE
            dim1 = VALUES(dim1), dim2 = VALUES(dim2), dim3 = VALUES(dim3),
            dim4 = VALUES(dim4), dim5 = VALUES(dim5), comment = VALUES(comment)
        """)
    int upsert(Evaluation evaluation);

    @Select(BASE_SELECT + " WHERE ev.student_id = #{studentId} ORDER BY ev.id DESC")
    List<Evaluation> findByStudent(@Param("studentId") Integer studentId);

    /** 评教分析：按教师聚合各维度均分（管理端） */
    @Select("""
        SELECT e.id AS teacherId, e.name AS teacherName, COUNT(*) AS count,
               ROUND(AVG(ev.dim1),2) AS dim1, ROUND(AVG(ev.dim2),2) AS dim2,
               ROUND(AVG(ev.dim3),2) AS dim3, ROUND(AVG(ev.dim4),2) AS dim4,
               ROUND(AVG(ev.dim5),2) AS dim5
        FROM hxt_evaluation ev
        JOIN emp e ON ev.teacher_id = e.id
        WHERE ev.eval_type = 2
        GROUP BY e.id, e.name
        ORDER BY count DESC
        """)
    List<Map<String, Object>> teacherSummary();

    /** 评教分析：按课程聚合 */
    @Select("""
        SELECT co.id AS courseId, co.name AS courseName, COUNT(*) AS count,
               ROUND(AVG(ev.dim1),2) AS dim1, ROUND(AVG(ev.dim2),2) AS dim2,
               ROUND(AVG(ev.dim3),2) AS dim3, ROUND(AVG(ev.dim4),2) AS dim4,
               ROUND(AVG(ev.dim5),2) AS dim5
        FROM hxt_evaluation ev
        JOIN course co ON ev.course_id = co.id
        WHERE ev.eval_type = 1
        GROUP BY co.id, co.name
        ORDER BY count DESC
        """)
    List<Map<String, Object>> courseSummary();

    /** 教师本人被评维度均值 */
    @Select("""
        SELECT e.id AS teacherId, e.name AS teacherName, COUNT(*) AS count,
               ROUND(AVG(ev.dim1),2) AS dim1, ROUND(AVG(ev.dim2),2) AS dim2,
               ROUND(AVG(ev.dim3),2) AS dim3, ROUND(AVG(ev.dim4),2) AS dim4,
               ROUND(AVG(ev.dim5),2) AS dim5
        FROM hxt_evaluation ev
        JOIN emp e ON ev.teacher_id = e.id
        WHERE ev.eval_type = 2 AND ev.teacher_id = #{empId}
        GROUP BY e.id, e.name
        """)
    List<Map<String, Object>> teacherSummaryByEmpId(@Param("empId") Integer empId);

    /** 某教师被评的留言 */
    @Select("""
        SELECT ev.id, ev.eval_type, ev.dim1, ev.dim2, ev.dim3, ev.dim4, ev.dim5,
               ev.comment, ev.create_time, s.name AS student_name, co.name AS course_name
        FROM hxt_evaluation ev
        LEFT JOIN student s ON ev.student_id = s.id
        LEFT JOIN course co ON ev.course_id = co.id
        WHERE ev.teacher_id = #{empId} AND ev.comment IS NOT NULL AND ev.comment != ''
        ORDER BY ev.id DESC
        LIMIT 50
        """)
    List<Map<String, Object>> commentsByTeacher(@Param("empId") Integer empId);

    /** 全部留言（管理端） */
    @Select("""
        SELECT ev.id, ev.eval_type, ev.dim1, ev.dim2, ev.dim3, ev.dim4, ev.dim5,
               ev.comment, ev.create_time, s.name AS student_name, co.name AS course_name, e.name AS teacher_name
        FROM hxt_evaluation ev
        LEFT JOIN student s ON ev.student_id = s.id
        LEFT JOIN course co ON ev.course_id = co.id
        LEFT JOIN emp e ON ev.teacher_id = e.id
        WHERE ev.comment IS NOT NULL AND ev.comment != ''
        ORDER BY ev.id DESC
        LIMIT 100
        """)
    List<Map<String, Object>> listComments();
}
