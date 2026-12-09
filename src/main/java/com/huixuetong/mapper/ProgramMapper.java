package com.huixuetong.mapper;

import com.huixuetong.pojo.HxtProgram;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface ProgramMapper {

    @Select("""
        <script>
        SELECT p.*,
               (SELECT COUNT(*) FROM clazz c WHERE c.program_id = p.id) AS clazz_count,
               (SELECT COUNT(*) FROM hxt_program_course pc WHERE pc.program_id = p.id) AS course_count
        FROM hxt_program p
        <where>
            <if test='name != null and name != ""'>AND p.name LIKE CONCAT('%',#{name},'%')</if>
            <if test='major != null and major != ""'>AND p.major = #{major}</if>
            <if test='grade != null'>AND p.grade = #{grade}</if>
        </where>
        ORDER BY p.grade DESC, p.major, p.version DESC
        LIMIT #{start}, #{pageSize}
        </script>
        """)
    List<HxtProgram> pageList(@Param("name") String name, @Param("major") String major,
                              @Param("grade") Integer grade, @Param("start") int start,
                              @Param("pageSize") int pageSize);

    @Select("""
        <script>
        SELECT COUNT(*) FROM hxt_program p
        <where>
            <if test='name != null and name != ""'>AND p.name LIKE CONCAT('%',#{name},'%')</if>
            <if test='major != null and major != ""'>AND p.major = #{major}</if>
            <if test='grade != null'>AND p.grade = #{grade}</if>
        </where>
        </script>
        """)
    long count(@Param("name") String name, @Param("major") String major, @Param("grade") Integer grade);

    /** 下拉用：全部启用方案 */
    @Select("SELECT p.*, (SELECT COUNT(*) FROM hxt_program_course pc WHERE pc.program_id = p.id) AS course_count " +
            "FROM hxt_program p WHERE p.status = 1 ORDER BY p.grade DESC, p.major")
    List<HxtProgram> findAllEnabled();

    @Select("SELECT p.*, (SELECT COUNT(*) FROM clazz c WHERE c.program_id = p.id) AS clazz_count " +
            "FROM hxt_program p WHERE p.id = #{id}")
    HxtProgram getById(Integer id);

    @Insert("INSERT INTO hxt_program (name, major, grade, term_count, total_credit, status, version, create_time) " +
            "VALUES (#{name}, #{major}, #{grade}, #{termCount}, #{totalCredit}, 1, 1, NOW())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(HxtProgram program);

    @Update("UPDATE hxt_program SET name=#{name}, major=#{major}, grade=#{grade}, " +
            "term_count=#{termCount}, total_credit=#{totalCredit}, status=#{status} WHERE id=#{id}")
    int update(HxtProgram program);

    @Delete("DELETE FROM hxt_program WHERE id = #{id}")
    int deleteById(Integer id);

    /** 是否已有班级绑定了该方案（绑定了就不允许删） */
    @Select("SELECT COUNT(*) FROM clazz WHERE program_id = #{programId}")
    int countBoundClazz(Integer programId);
}
