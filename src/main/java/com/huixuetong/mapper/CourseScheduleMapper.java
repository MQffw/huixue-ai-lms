package com.huixuetong.mapper;

import com.huixuetong.pojo.CourseSchedule;
import org.apache.ibatis.annotations.*;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface CourseScheduleMapper {

    @Select("""
        SELECT cs.id, cs.clazz_id, cs.course_id, cs.teacher_id, cs.class_date,
               cs.start_time, cs.end_time, cs.room, cs.create_time,
               c.name AS clazz_name, co.name AS course_name, e.name AS teacher_name
        FROM course_schedule cs
        LEFT JOIN clazz c ON cs.clazz_id = c.id
        LEFT JOIN course co ON cs.course_id = co.id
        LEFT JOIN emp e ON cs.teacher_id = e.id
        WHERE cs.class_date = #{date}
        ORDER BY cs.clazz_id, cs.start_time
        """)
    List<CourseSchedule> findByDate(LocalDate date);

    @Select("""
        SELECT cs.id, cs.clazz_id, cs.course_id, cs.teacher_id, cs.class_date,
               cs.start_time, cs.end_time, cs.room, cs.create_time,
               c.name AS clazz_name, co.name AS course_name, e.name AS teacher_name
        FROM course_schedule cs
        LEFT JOIN clazz c ON cs.clazz_id = c.id
        LEFT JOIN course co ON cs.course_id = co.id
        LEFT JOIN emp e ON cs.teacher_id = e.id
        WHERE cs.clazz_id = #{clazzId} AND cs.class_date = #{date}
        ORDER BY cs.start_time
        """)
    List<CourseSchedule> findByClazzIdAndDate(@Param("clazzId") Integer clazzId, @Param("date") LocalDate date);

    @Select("""
        SELECT cs.id, cs.clazz_id, cs.course_id, cs.teacher_id, cs.class_date,
               cs.start_time, cs.end_time, cs.room, cs.create_time,
               c.name AS clazz_name, co.name AS course_name, e.name AS teacher_name
        FROM course_schedule cs
        LEFT JOIN clazz c ON cs.clazz_id = c.id
        LEFT JOIN course co ON cs.course_id = co.id
        LEFT JOIN emp e ON cs.teacher_id = e.id
        WHERE cs.clazz_id = #{clazzId}
        ORDER BY cs.class_date, cs.start_time
        """)
    List<CourseSchedule> findByClazzId(Integer clazzId);

    /** 我任课的班级 ID（去重） */
    @Select("SELECT DISTINCT clazz_id FROM course_schedule WHERE teacher_id = #{empId}")
    List<Integer> findClazzIdsByTeacher(@Param("empId") Integer empId);

    /** 我的课表：某日期段内我任课的排课 */
    @Select("""
        SELECT cs.id, cs.clazz_id, cs.course_id, cs.teacher_id, cs.class_date,
               cs.start_time, cs.end_time, cs.room, cs.create_time,
               c.name AS clazz_name, co.name AS course_name, e.name AS teacher_name
        FROM course_schedule cs
        LEFT JOIN clazz c ON cs.clazz_id = c.id
        LEFT JOIN course co ON cs.course_id = co.id
        LEFT JOIN emp e ON cs.teacher_id = e.id
        WHERE cs.teacher_id = #{empId}
          AND (#{begin} IS NULL OR cs.class_date >= #{begin})
          AND (#{end} IS NULL OR cs.class_date <= #{end})
        ORDER BY cs.class_date, cs.start_time
        """)
    List<CourseSchedule> findByTeacher(@Param("empId") Integer empId,
                                       @Param("begin") LocalDate begin,
                                       @Param("end") LocalDate end);

    /** 某班级课表（日期段） */
    @Select("""
        SELECT cs.id, cs.clazz_id, cs.course_id, cs.teacher_id, cs.class_date,
               cs.start_time, cs.end_time, cs.room, cs.create_time,
               c.name AS clazz_name, co.name AS course_name, e.name AS teacher_name
        FROM course_schedule cs
        LEFT JOIN clazz c ON cs.clazz_id = c.id
        LEFT JOIN course co ON cs.course_id = co.id
        LEFT JOIN emp e ON cs.teacher_id = e.id
        WHERE cs.clazz_id = #{clazzId}
          AND (#{begin} IS NULL OR cs.class_date >= #{begin})
          AND (#{end} IS NULL OR cs.class_date <= #{end})
        ORDER BY cs.class_date, cs.start_time
        """)
    List<CourseSchedule> findByClazzBetween(@Param("clazzId") Integer clazzId,
                                            @Param("begin") LocalDate begin,
                                            @Param("end") LocalDate end);

    /** 本班可评价的「课程 + 任课教师」组合 */
    @Select("""
        SELECT DISTINCT cs.course_id AS courseId, cs.teacher_id AS teacherId,
               co.name AS courseName, e.name AS teacherName
        FROM course_schedule cs
        LEFT JOIN course co ON cs.course_id = co.id
        LEFT JOIN emp e ON cs.teacher_id = e.id
        WHERE cs.clazz_id = #{clazzId}
        """)
    List<java.util.Map<String, Object>> findEvaluableItems(@Param("clazzId") Integer clazzId);

    // ===== 级联删除 =====
    @Delete("DELETE FROM course_schedule WHERE course_id = #{courseId}")
    int deleteByCourseId(Integer courseId);

    /** 批量写入排课（自动排课落库用） */
    @org.apache.ibatis.annotations.Insert("""
        <script>
        INSERT INTO course_schedule
          (clazz_id, course_id, teacher_id, term_id, class_date, start_time, end_time, room, room_id, create_time)
        VALUES
        <foreach collection='list' item='it' separator=','>
          (#{it.clazzId}, #{it.courseId}, #{it.teacherId}, #{it.termId}, #{it.classDate},
           #{it.startTime}, #{it.endTime}, #{it.room}, #{it.roomId}, NOW())
        </foreach>
        </script>
        """)
    int batchInsert(@org.apache.ibatis.annotations.Param("list") List<com.huixuetong.pojo.CourseSchedule> list);

    /** 按学期 + 班级清除既有排课（重排前清空） */
    @org.apache.ibatis.annotations.Delete("""
        <script>
        DELETE FROM course_schedule WHERE term_id = #{termId} AND clazz_id IN
        <foreach collection='clazzIds' item='cid' open='(' separator=',' close=')'>#{cid}</foreach>
        </script>
        """)
    int deleteByTermAndClazzIds(@org.apache.ibatis.annotations.Param("termId") Integer termId,
                                @org.apache.ibatis.annotations.Param("clazzIds") List<Integer> clazzIds);

    /** 我是否在这个班教这门课 */
    @org.apache.ibatis.annotations.Select("SELECT COUNT(*) FROM course_schedule " +
            "WHERE teacher_id = #{uid} AND clazz_id = #{clazzId} AND course_id = #{courseId}")
    int countTeacherOf(@org.apache.ibatis.annotations.Param("uid") Integer uid,
                       @org.apache.ibatis.annotations.Param("clazzId") Integer clazzId,
                       @org.apache.ibatis.annotations.Param("courseId") Integer courseId);

    /** 我是否在任意班教过这门课 */
    @org.apache.ibatis.annotations.Select("SELECT COUNT(*) FROM course_schedule " +
            "WHERE teacher_id = #{uid} AND course_id = #{courseId}")
    int countTeacherOfCourse(@org.apache.ibatis.annotations.Param("uid") Integer uid,
                             @org.apache.ibatis.annotations.Param("courseId") Integer courseId);

    /** 我在这个班教的所有课程 */
    @org.apache.ibatis.annotations.Select("SELECT DISTINCT course_id FROM course_schedule " +
            "WHERE teacher_id = #{uid} AND clazz_id = #{clazzId}")
    List<Integer> findCourseIdsByTeacherAndClazz(@org.apache.ibatis.annotations.Param("uid") Integer uid,
                                                 @org.apache.ibatis.annotations.Param("clazzId") Integer clazzId);

    /** 某教师的课表：按教学周号过滤（week 为空则整学期），返回行带 week_no */
    @org.apache.ibatis.annotations.Select("""
        <script>
        SELECT s.id, s.clazz_id, s.course_id, s.teacher_id, s.term_id, s.class_date,
               s.start_time, s.end_time, COALESCE(r.code, s.room) AS room_name,
               c.name AS clazz_name, co.name AS course_name,
               FLOOR(DATEDIFF(s.class_date, DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)) / 7) + 1 AS week_no,
               ((DAYOFWEEK(s.class_date) + 5) % 7) AS day_idx,
               TIME_FORMAT(s.start_time, '%H:%i') AS start_hm
        FROM course_schedule s
        JOIN hxt_term t ON t.id = s.term_id
        LEFT JOIN clazz c ON c.id = s.clazz_id
        LEFT JOIN course co ON co.id = s.course_id
        LEFT JOIN hxt_room r ON r.id = s.room_id
        WHERE s.teacher_id = #{teacherId}
        <if test='termId != null'> AND s.term_id = #{termId}</if>
        <if test='week != null'> AND FLOOR(DATEDIFF(s.class_date, DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)) / 7) + 1 = #{week}</if>
        ORDER BY s.class_date, s.start_time
        </script>
        """)
    List<java.util.Map<String, Object>> findTeacherTimetable(@org.apache.ibatis.annotations.Param("teacherId") Integer teacherId,
                                                      @org.apache.ibatis.annotations.Param("termId") Integer termId,
                                                      @org.apache.ibatis.annotations.Param("week") Integer week);

    /** 某班级某学期的全部排课（AI 查课表用，room 取教室主数据编号） */
    @Select("""
        SELECT cs.id, cs.clazz_id, cs.course_id, cs.teacher_id, cs.term_id, cs.class_date,
               cs.start_time, cs.end_time, COALESCE(r.code, cs.room) AS room, cs.create_time,
               c.name AS clazz_name, co.name AS course_name, e.name AS teacher_name
        FROM course_schedule cs
        LEFT JOIN clazz c ON cs.clazz_id = c.id
        LEFT JOIN course co ON cs.course_id = co.id
        LEFT JOIN emp e ON cs.teacher_id = e.id
        LEFT JOIN hxt_room r ON r.id = cs.room_id
        WHERE cs.clazz_id = #{clazzId} AND cs.term_id = #{termId}
        ORDER BY cs.class_date, cs.start_time
        """)
    List<CourseSchedule> findByClazzIdAndTerm(@Param("clazzId") Integer clazzId, @Param("termId") Integer termId);

    /** 该课程被多少条排课引用（删除课程前的保护性校验） */
    @org.apache.ibatis.annotations.Select("SELECT COUNT(*) FROM course_schedule WHERE course_id = #{courseId}")
    int countByCourseId(Integer courseId);

    /** 某学期各教师的课程数/班级数（教师课表列表用） */
    @Select("""
        SELECT s.teacher_id AS teacher_id,
               COUNT(DISTINCT s.course_id) AS course_count,
               COUNT(DISTINCT s.clazz_id) AS clazz_count
        FROM course_schedule s
        WHERE s.teacher_id IS NOT NULL
          AND (#{termId} IS NULL OR s.term_id = #{termId})
        GROUP BY s.teacher_id
        """)
    List<java.util.Map<String, Object>> teacherCourseSummary(@Param("termId") Integer termId);

    /** 某学期各教师的总课次与峰值周课次（周号按学期开始日期折算） */
    @Select("""
        SELECT x.teacher_id AS teacher_id,
               MAX(x.cnt) AS peak_weekly,
               SUM(x.cnt) AS session_count
        FROM (
            SELECT s.teacher_id AS teacher_id,
                   FLOOR(DATEDIFF(s.class_date, DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)) / 7) AS week_no,
                   COUNT(*) AS cnt
            FROM course_schedule s
            JOIN hxt_term t ON t.id = s.term_id
            WHERE s.teacher_id IS NOT NULL
              AND (#{termId} IS NULL OR s.term_id = #{termId})
            GROUP BY s.teacher_id, FLOOR(DATEDIFF(s.class_date, DATE_SUB(t.begin_date, INTERVAL WEEKDAY(t.begin_date) DAY)) / 7)
        ) x
        GROUP BY x.teacher_id
        """)
    List<java.util.Map<String, Object>> teacherLoadSummary(@Param("termId") Integer termId);

    @Delete("DELETE FROM course_schedule WHERE clazz_id = #{clazzId}")
    int deleteByClazzId(Integer clazzId);

    // ===== CRUD =====
    @Insert("INSERT INTO course_schedule (clazz_id, course_id, teacher_id, class_date, start_time, end_time, room, create_time) " +
            "VALUES (#{clazzId}, #{courseId}, #{teacherId}, #{classDate}, #{startTime}, #{endTime}, #{room}, NOW())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(CourseSchedule schedule);

    @Update("UPDATE course_schedule SET clazz_id=#{clazzId}, course_id=#{courseId}, teacher_id=#{teacherId}, " +
            "class_date=#{classDate}, start_time=#{startTime}, end_time=#{endTime}, room=#{room} WHERE id=#{id}")
    int update(CourseSchedule schedule);

    @Delete("DELETE FROM course_schedule WHERE id = #{id}")
    int deleteById(Integer id);
}
