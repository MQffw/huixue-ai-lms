package com.huixuetong.service;

import com.huixuetong.pojo.HxtProgram;
import com.huixuetong.pojo.HxtProgramCourse;
import com.huixuetong.pojo.PageResult;

import java.util.List;
import java.util.Map;

/**
 * 培养方案：按「专业 + 年级」制定，班级绑定后学生自动继承。
 */
public interface ProgramService {

    PageResult<HxtProgram> page(String name, String major, Integer grade, int page, int pageSize);

    /** 下拉用：全部启用方案 */
    List<HxtProgram> listAll();

    HxtProgram getById(Integer id);

    void add(HxtProgram program);

    void update(HxtProgram program);

    /** 已绑定班级的方案不允许删除 */
    void delete(Integer id);

    List<HxtProgramCourse> courses(Integer programId);

    void addCourse(Integer programId, HxtProgramCourse item);

    void updateCourse(HxtProgramCourse item);

    void deleteCourse(Integer pcId);

    /** 班级绑定方案 + 设置当前学期进度 */
    void bindClazz(Integer clazzId, Integer programId, Integer currentTermNo);

    /**
     * 学生端「我的培养方案」：按学期分组，标出已修 / 在读 / 未修。
     */
    Map<String, Object> studentProgram(Integer studentId);
}
