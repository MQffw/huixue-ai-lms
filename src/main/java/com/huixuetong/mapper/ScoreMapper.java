package com.huixuetong.mapper;

import com.huixuetong.pojo.Score;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

@Mapper
public interface ScoreMapper {

    @Select("""
        SELECT sc.id, sc.exam_id, sc.student_id, sc.score, sc.exam_rank AS `rank`, sc.remark, sc.create_time,
               s.name AS student_name, e.name AS exam_name
        FROM score sc
        LEFT JOIN student s ON sc.student_id = s.id
        LEFT JOIN exam e ON sc.exam_id = e.id
        WHERE sc.student_id = #{studentId}
        ORDER BY e.exam_date DESC
        """)
    List<Score> findByStudentId(Integer studentId);

    /**
     * 学生按课程聚合的最高分与是否及格（培养方案「已修/未修」判定用）。
     * 只统计挂了课程 id 的考试。
     */
    @Select("""
        SELECT e.course_id AS courseId,
               MAX(sc.score) AS score,
               MAX(CASE WHEN sc.score >= e.pass_score THEN 1 ELSE 0 END) AS passed
        FROM score sc
        JOIN exam e ON e.id = sc.exam_id
        WHERE sc.student_id = #{studentId} AND e.course_id IS NOT NULL
        GROUP BY e.course_id
        """)
    List<Map<String, Object>> findCourseScores(Integer studentId);

    /** 单条成绩（删除/修改前做范围校验用） */
    @Select("SELECT id, exam_id, student_id, score, exam_rank AS `rank`, remark, create_time FROM score WHERE id = #{id}")
    Score findById(Integer id);

    @Select("""
        SELECT sc.id, sc.exam_id, sc.student_id, sc.score, sc.exam_rank AS `rank`, sc.remark, sc.create_time,
               s.name AS student_name, e.name AS exam_name
        FROM score sc
        LEFT JOIN student s ON sc.student_id = s.id
        LEFT JOIN exam e ON sc.exam_id = e.id
        WHERE sc.exam_id = #{examId}
        ORDER BY sc.score DESC
        """)
    List<Score> findByExamId(Integer examId);

    @Select("""
        SELECT AVG(sc.score) AS avg_score, MAX(sc.score) AS max_score,
               MIN(sc.score) AS min_score, COUNT(*) AS total_count,
               SUM(CASE WHEN sc.score < e.pass_score THEN 1 ELSE 0 END) AS fail_count
        FROM score sc
        JOIN exam e ON sc.exam_id = e.id
        WHERE sc.exam_id = #{examId}
        """)
    Map<String, Object> getExamStats(Integer examId);

    @Select("""
        SELECT sc.id, sc.exam_id, sc.student_id, sc.score, sc.exam_rank AS `rank`, sc.remark, sc.create_time,
               s.name AS student_name, e.name AS exam_name
        FROM score sc
        LEFT JOIN student s ON sc.student_id = s.id
        LEFT JOIN exam e ON sc.exam_id = e.id
        WHERE sc.exam_id = #{examId} AND sc.score < #{passScore}
        ORDER BY sc.score
        """)
    List<Score> findFailingByExamId(@Param("examId") Integer examId, @Param("passScore") Integer passScore);

    @Insert("INSERT INTO score (exam_id, student_id, score, exam_rank, remark, create_time) VALUES (#{examId}, #{studentId}, #{score}, #{rank}, #{remark}, NOW())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Score s);

    @Update("UPDATE score SET exam_id=#{examId}, student_id=#{studentId}, score=#{score}, exam_rank=#{rank}, remark=#{remark} WHERE id=#{id}")
    int update(Score s);

    @Delete("DELETE FROM score WHERE id = #{id}")
    int deleteById(Integer id);

    /** 查询全部成绩（含学生名+考试名），用于无 examId 时全量查询 */
    @Select("""
        SELECT sc.id, sc.exam_id, sc.student_id, sc.score, sc.exam_rank AS `rank`, sc.remark, sc.create_time,
               s.name AS student_name, e.name AS exam_name
        FROM score sc
        LEFT JOIN student s ON sc.student_id = s.id
        LEFT JOIN exam e ON sc.exam_id = e.id
        ORDER BY sc.create_time DESC
        """)
    List<Score> findAllWithNames();

    @Select("""
            <script>
            SELECT sc.id, sc.exam_id, sc.student_id, sc.score, sc.exam_rank AS `rank`, sc.remark, sc.create_time,
                   s.name AS student_name, e.name AS exam_name
            FROM score sc
            LEFT JOIN student s ON sc.student_id = s.id
            LEFT JOIN exam e ON sc.exam_id = e.id
            <where>
                <if test="examId != null"> AND sc.exam_id = #{examId} </if>
                <if test="studentName != null and studentName != ''"> AND s.name LIKE CONCAT('%', #{studentName}, '%') </if>
                <if test="restrict">
                    AND (
                        EXISTS (SELECT 1 FROM course_schedule cs
                                WHERE cs.teacher_id = #{uid} AND cs.clazz_id = e.clazz_id
                                  AND cs.course_id = e.course_id)
                        <if test="masterIds != null and masterIds.size() > 0">
                            OR s.clazz_id IN
                            <foreach collection="masterIds" item="cid" open="(" separator="," close=")">#{cid}</foreach>
                        </if>
                    )
                </if>
            </where>
            ORDER BY sc.create_time DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Score> findPage(@Param("examId") Integer examId,
                         @Param("studentName") String studentName,
                         @Param("restrict") boolean restrict,
                         @Param("uid") Integer uid,
                         @Param("masterIds") List<Integer> masterIds,
                         @Param("offset") int offset,
                         @Param("limit") int limit);

    @Select("""
            <script>
            SELECT COUNT(*) FROM score sc
            LEFT JOIN student s ON sc.student_id = s.id
            LEFT JOIN exam e ON sc.exam_id = e.id
            <where>
                <if test="examId != null"> AND sc.exam_id = #{examId} </if>
                <if test="studentName != null and studentName != ''"> AND s.name LIKE CONCAT('%', #{studentName}, '%') </if>
                <if test="restrict">
                    AND (
                        EXISTS (SELECT 1 FROM course_schedule cs
                                WHERE cs.teacher_id = #{uid} AND cs.clazz_id = e.clazz_id
                                  AND cs.course_id = e.course_id)
                        <if test="masterIds != null and masterIds.size() > 0">
                            OR s.clazz_id IN
                            <foreach collection="masterIds" item="cid" open="(" separator="," close=")">#{cid}</foreach>
                        </if>
                    )
                </if>
            </where>
            </script>
            """)
    long countPage(@Param("examId") Integer examId,
                   @Param("studentName") String studentName,
                   @Param("restrict") boolean restrict,
                   @Param("uid") Integer uid,
                   @Param("masterIds") List<Integer> masterIds);

    /** 批量删除成绩 */
    @Delete("<script> DELETE FROM score WHERE id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            " </script>")
    int deleteByIds(@Param("ids") List<Integer> ids);
}
