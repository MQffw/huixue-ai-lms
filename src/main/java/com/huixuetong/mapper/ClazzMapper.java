package com.huixuetong.mapper;

import com.huixuetong.pojo.Clazz;
import com.huixuetong.pojo.ClazzQueryParam;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ClazzMapper {
    List<Clazz> pageList(ClazzQueryParam param);

    Long count(ClazzQueryParam param);

    void deleteById(Integer id);

    void deleteByIds(@org.apache.ibatis.annotations.Param("ids") List<Integer> ids);

    void insert(Clazz clazz);

    Clazz getById(Integer id);

    void updateById(Clazz clazz);

    List<Clazz> listAll();

    /** 我当班主任的班级 ID */
    @org.apache.ibatis.annotations.Select("SELECT id FROM clazz WHERE master_id = #{empId}")
    List<Integer> findIdsByMasterId(@org.apache.ibatis.annotations.Param("empId") Integer empId);

    /** 按 ID 集合查班级（教师可见范围下拉用） */
    @org.apache.ibatis.annotations.Select("""
        <script>
        SELECT id, name FROM clazz
        WHERE id IN
        <foreach collection="list" item="id" open="(" separator="," close=")">#{id}</foreach>
        ORDER BY create_time DESC
        </script>
        """)
    List<Clazz> findByIds(List<Integer> ids);

    /** 我是不是这个班的班主任 */
    @org.apache.ibatis.annotations.Select("SELECT COUNT(*) FROM clazz WHERE id = #{clazzId} AND master_id = #{uid}")
    int countMaster(@org.apache.ibatis.annotations.Param("clazzId") Integer clazzId,
                    @org.apache.ibatis.annotations.Param("uid") Integer uid);


    /** 班级绑定培养方案 + 设置当前学期进度 */
    @org.apache.ibatis.annotations.Update("UPDATE clazz SET program_id = #{programId}, " +
            "current_term_no = #{currentTermNo}, update_time = NOW() WHERE id = #{clazzId}")
    int bindProgram(@org.apache.ibatis.annotations.Param("clazzId") Integer clazzId,
                    @org.apache.ibatis.annotations.Param("programId") Integer programId,
                    @org.apache.ibatis.annotations.Param("currentTermNo") Integer currentTermNo);
}
