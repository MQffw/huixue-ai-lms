package com.huixuetong.mapper;

import com.huixuetong.pojo.Course;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface CourseMapper {

    // ===== 分页+搜索 =====
    @Select("""
        <script>
        SELECT co.id, co.name, co.subject, co.hours, co.description, co.teacher_id,
               e.name AS teacher_name, co.create_time
        FROM course co LEFT JOIN emp e ON e.id = co.teacher_id
        <where>
            <if test='name != null and name != ""'>AND co.name LIKE CONCAT('%',#{name},'%')</if>
            <if test='subject != null'>AND co.subject = #{subject}</if>
        </where>
        ORDER BY co.subject, co.id LIMIT #{start}, #{pageSize}
        </script>
        """)
    List<Course> pageList(@Param("name") String name, @Param("subject") Integer subject,
                          @Param("start") int start, @Param("pageSize") int pageSize);

    @Select("""
        <script>
        SELECT COUNT(*) FROM course
        <where>
            <if test='name != null and name != ""'>AND name LIKE CONCAT('%',#{name},'%')</if>
            <if test='subject != null'>AND subject = #{subject}</if>
        </where>
        </script>
        """)
    long count(@Param("name") String name, @Param("subject") Integer subject);

    // ===== 基础CRUD =====
    @Select("SELECT co.id, co.name, co.subject, co.hours, co.description, co.teacher_id, e.name AS teacher_name, " +
            "co.create_time, co.update_time FROM course co LEFT JOIN emp e ON e.id = co.teacher_id " +
            "ORDER BY co.subject, co.id")
    List<Course> findAll();

    @Select("SELECT co.id, co.name, co.subject, co.hours, co.description, co.teacher_id, e.name AS teacher_name, " +
            "co.create_time, co.update_time FROM course co LEFT JOIN emp e ON e.id = co.teacher_id WHERE co.id = #{id}")
    Course getById(Integer id);

    @Select("SELECT co.id, co.name, co.subject, co.hours, co.description, co.teacher_id, e.name AS teacher_name, " +
            "co.create_time, co.update_time FROM course co LEFT JOIN emp e ON e.id = co.teacher_id " +
            "WHERE co.subject = #{subject} ORDER BY co.id")
    List<Course> findBySubject(Integer subject);

    @Insert("INSERT INTO course (name, subject, hours, description, teacher_id, create_time) " +
            "VALUES (#{name}, #{subject}, #{hours}, #{description}, #{teacherId}, NOW())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Course course);

    @Update("UPDATE course SET name=#{name}, subject=#{subject}, hours=#{hours}, description=#{description}, " +
            "teacher_id=#{teacherId} WHERE id=#{id}")
    int update(Course course);

    @Delete("DELETE FROM course WHERE id = #{id}")
    int deleteById(Integer id);

    @Delete("<script>DELETE FROM course WHERE id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    int deleteByIds(@Param("ids") List<Integer> ids);

    /** 该课程在给定班级集合内是否有排课（学情报告数据范围校验用） */
    @Select("""
        <script>
        SELECT COUNT(*) FROM course_schedule
        WHERE course_id = #{courseId} AND clazz_id IN
        <foreach collection='clazzIds' item='cid' open='(' separator=',' close=')'>#{cid}</foreach>
        </script>
        """)
    int countSchedulesInClazz(@Param("courseId") Integer courseId,
                              @Param("clazzIds") List<Integer> clazzIds);
}
