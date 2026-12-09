package com.huixuetong.mapper;

import com.huixuetong.pojo.Emp;
import com.huixuetong.pojo.EmpQueryParam;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

@Mapper
public interface EmpMapper {
    
    /** 按工号查询（登录使用） */
    Emp findByEmpNo(String empNo);
    Emp findByPhone(@Param("phone") String phone);
    List<Emp> pageList(EmpQueryParam param);
    Long count(EmpQueryParam param);
    int deleteByIds(@Param("ids") List<Integer> ids);
    
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Emp emp);
    
    Emp getById(Integer id);
    int updateById(Emp emp);
    List<Emp> findAll();
    
    List<Map<String, Object>> countEmpJobData();
    List<Map<String, Object>> countEmpGenderData();

    /** 自行改密：同时清掉「必须改密」标记 */
    int updatePassword(@Param("id") Integer id, @Param("newPassword") String newPassword);

    /** 管理员重置为默认密码：置「必须改密」标记 */
    int resetPassword(@Param("id") Integer id, @Param("newPassword") String newPassword);

    /** 写入登录失败次数与锁定时间 */
    int updateLoginState(@Param("id") Integer id,
                         @Param("failCount") Integer failCount,
                         @Param("lockedUntil") java.time.LocalDateTime lockedUntil);

    /** 取当前年份+身份码下最大的 5 位序号，用于自动生成工号 */
    @Select("SELECT IFNULL(MAX(CAST(SUBSTRING(emp_no, 6) AS UNSIGNED)), 0) FROM emp WHERE emp_no LIKE CONCAT(#{prefix}, '%')")
    int maxAccountSeq(@Param("prefix") String prefix);

    /** 密码迁移专用：先判断是否还有待迁移账号，避免每次启动全量读取密码 */
    @Select("SELECT COUNT(*) FROM emp WHERE password IS NULL OR password = '' OR password NOT LIKE '$2%'")
    long countPasswordsToMigrate();

    /** 密码迁移专用：id + 账号 + 当前密码（明文或密文） */
    @Select("SELECT id, emp_no AS account, password FROM emp")
    List<Map<String, Object>> findAllPasswords();
}
