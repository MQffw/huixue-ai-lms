package com.huixuetong.mapper;

import com.huixuetong.pojo.HxtProgramCourse;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface ProgramCourseMapper {

    @Select("""
        SELECT pc.id, pc.program_id, pc.course_id, pc.term_no, pc.course_type, pc.credit,
               pc.hours, pc.create_time,
               co.name AS course_name, co.subject,
               COALESCE(pc.teacher_id, co.teacher_id) AS teacher_id,
               e.name AS teacher_name
        FROM hxt_program_course pc
        JOIN course co ON co.id = pc.course_id
        LEFT JOIN emp e ON e.id = COALESCE(pc.teacher_id, co.teacher_id)
        WHERE pc.program_id = #{programId}
        ORDER BY pc.term_no, co.subject, co.id
        """)
    List<HxtProgramCourse> findByProgram(Integer programId);

    /** 排课装配用：某方案某学期的必修课（选修与实践不参与自动排课） */
    @Select("""
        SELECT pc.id, pc.program_id, pc.course_id, pc.term_no, pc.course_type, pc.credit,
               pc.hours, pc.create_time,
               co.name AS course_name, co.subject,
               COALESCE(pc.teacher_id, co.teacher_id) AS teacher_id,
               e.name AS teacher_name
        FROM hxt_program_course pc
        JOIN course co ON co.id = pc.course_id
        LEFT JOIN emp e ON e.id = COALESCE(pc.teacher_id, co.teacher_id)
        WHERE pc.program_id = #{programId} AND pc.term_no = #{termNo} AND pc.course_type = 1
        ORDER BY co.id
        """)
    List<HxtProgramCourse> findRequiredByTerm(@Param("programId") Integer programId,
                                              @Param("termNo") Integer termNo);

    @Select("SELECT * FROM hxt_program_course WHERE id = #{id}")
    HxtProgramCourse getById(Integer id);

    @Insert("INSERT INTO hxt_program_course (program_id, course_id, term_no, course_type, credit, hours, " +
            "teacher_id, create_time) VALUES (#{programId}, #{courseId}, #{termNo}, #{courseType}, #{credit}, " +
            "#{hours}, #{teacherId}, NOW())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(HxtProgramCourse item);

    @Update("UPDATE hxt_program_course SET term_no=#{termNo}, course_type=#{courseType}, " +
            "credit=#{credit}, hours=#{hours}, teacher_id=#{teacherId} WHERE id=#{id}")
    int update(HxtProgramCourse item);

    @Delete("DELETE FROM hxt_program_course WHERE id = #{id}")
    int deleteById(Integer id);

    @Delete("DELETE FROM hxt_program_course WHERE program_id = #{programId}")
    int deleteByProgram(Integer programId);

    /** 某方案下所有课程的总学分 */
    @Select("SELECT COALESCE(SUM(credit), 0) FROM hxt_program_course WHERE program_id = #{programId}")
    java.math.BigDecimal sumCredit(Integer programId);
}
