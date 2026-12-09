package com.huixuetong.mapper;

import com.huixuetong.pojo.Student;
import com.huixuetong.pojo.StudentQueryParam;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

@Mapper
public interface StudentMapper {
    
    List<Student> pageList(StudentQueryParam param);
    Long count(StudentQueryParam param);
    int deleteByIds(@Param("ids") List<Integer> ids);
    
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Student student);
    
    Student getById(Integer id);

    /** 按学号查询（登录使用） */
    Student findByNo(@Param("no") String no);

    /** 写入登录失败次数与锁定时间 */
    int updateLoginState(@Param("id") Integer id,
                         @Param("failCount") Integer failCount,
                         @Param("lockedUntil") java.time.LocalDateTime lockedUntil);

    /** 自行改密：同时清掉「必须改密」标记 */
    int updatePassword(@Param("id") Integer id, @Param("newPassword") String newPassword);

    /** 管理员重置为默认密码：置「必须改密」标记 */
    int resetPassword(@Param("id") Integer id, @Param("newPassword") String newPassword);

    /** 取当前年份+身份码下最大的 5 位序号，用于自动生成学号 */
    @Select("SELECT IFNULL(MAX(CAST(SUBSTRING(no, 6) AS UNSIGNED)), 0) FROM student WHERE no LIKE CONCAT(#{prefix}, '%')")
    int maxAccountSeq(@Param("prefix") String prefix);

    /** 密码迁移专用：先判断是否还有待迁移账号 */
    @Select("SELECT COUNT(*) FROM student WHERE password IS NULL OR password = '' OR password NOT LIKE '$2%'")
    long countPasswordsToMigrate();

    /** 密码迁移专用：id + 学号 + 当前密码 */
    @Select("SELECT id, no AS account, password FROM student")
    List<Map<String, Object>> findAllPasswords();
    int updateById(Student student);
    
    List<Map<String, Object>> countStudentClazzData();
    List<Map<String, Object>> countStudentGenderData();

    @Select("SELECT s.*, c.name AS clazz_name FROM student s LEFT JOIN clazz c ON s.clazz_id = c.id ORDER BY s.id")
    @Results({
        @Result(property = "clazzName", column = "clazz_name")
    })
    List<Student> findAll();
}
