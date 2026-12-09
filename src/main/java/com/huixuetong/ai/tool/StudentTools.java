package com.huixuetong.ai.tool;

import com.huixuetong.mapper.ClazzMapper;
import com.huixuetong.mapper.StudentMapper;
import com.huixuetong.pojo.Clazz;
import com.huixuetong.pojo.Student;
import com.huixuetong.pojo.StudentQueryParam;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 学生域 Tool（6 个）
 *
 * 模板化 description 格式：
 *   用途 | 参数 | 返回格式 | 边界/限制
 */
@Component
public class StudentTools {

    @Autowired
    private StudentMapper studentMapper;

    @Autowired
    private ClazzMapper clazzMapper;

    @Autowired
    private com.huixuetong.security.scope.ScopeHelper scopeHelper;

    /**
     * 按学生 ID 查询详情
     * @param studentId 学生 ID（正整数，与 emp.id 不同源）
     * @return 姓名/学号/性别/班级等 KV；未找到返回 "未找到ID为X的学生"
     */
    @Tool(description = """
            按学生ID查询单个学生详情。
            参数：
              - studentId: 学生ID（正整数，必填）
            返回格式：ID=.., 姓名=.., 学号=.., 性别=男/女, 班级=..
            边界：未找到时返回 "未找到ID为X的学生"
            示例：getStudentById(1) → "ID=1, 姓名=张三, 学号=2026100001, 性别=男, 班级=Java1班"
            """)
    public String getStudentById(Integer studentId) {
        Integer self = scopeHelper.currentStudentId();
        if (self != null) {
            studentId = self;   // 学生账号强制查本人，忽略传入 ID
        } else if (!scopeHelper.canSeeStudent(studentId)) {
            return "该学生不在你负责的班级范围内，无法查询";
        }
        Student s = studentMapper.getById(studentId);
        if (s == null) return "未找到ID为" + studentId + "的学生";
        return formatStudent(s);
    }

    /**
     * 按姓名模糊搜索学生
     * @param name 支持部分匹配，至少 1 个字符
     * @return 最多 100 条记录；每条用 "\n---\n" 分隔；无结果返回 "未找到姓名包含「X」的学生"
     */
    @Tool(description = """
            按姓名模糊搜索学生（LIKE %name%）。
            参数：
              - name: 姓名关键词（至少1个字符，必填）
            返回格式：每条记录一行（ID=..,姓名=..,...），最多100条，用 --- 分隔
            边界：无结果时返回 "未找到姓名包含「X」的学生"
            示例：findStudentsByName("张") → "ID=1, 姓名=张三, ...\n---\nID=2, 姓名=张四, ..."
            """)
    public String findStudentsByName(String name) {
        if (scopeHelper.isStudent()) {
            return "学生账号只能查询本人信息，请直接问“我的成绩/我的考勤”";
        }
        StudentQueryParam param = new StudentQueryParam();
        param.setName(name);
        param.setPageSize(100);
        List<Student> list = studentMapper.pageList(param);
        if (list.isEmpty()) return "未找到姓名包含「" + name + "」的学生";
        return list.stream().map(this::formatStudent).collect(Collectors.joining("\n---\n"));
    }

    /**
     * 按班级 ID 查学生列表
     * @param clazzId 班级 ID
     * @return "共N名学生：" + 学生 KV 列表；无结果返回 "班级ID=X下没有学生"
     */
    @Tool(description = """
            查询某班级下的全部学生列表。
            参数：
              - clazzId: 班级ID（整数，必填）
            返回格式："共N名学生：\n" + 每行一条学生记录
            边界：无学生时返回 "班级ID=X下没有学生"
            """)
    public String findStudentsByClazzId(Integer clazzId) {
        if (scopeHelper.isStudent()) {
            return "学生账号只能查询本人信息，无法按班级检索名单";
        }
        if (!scopeHelper.canSeeClazz(clazzId)) {
            return "该班级不在你的负责范围内，无法查询";
        }
        StudentQueryParam param = new StudentQueryParam();
        param.setClazzId(clazzId);
        param.setPageSize(100);
        List<Student> list = studentMapper.pageList(param);
        if (list.isEmpty()) return "班级ID=" + clazzId + "下没有学生";
        return "共" + list.size() + "名学生：\n" +
                list.stream().map(this::formatStudent).collect(Collectors.joining("\n---\n"));
    }

    private String formatStudent(Student s) {
        return "ID=" + s.getId() +
                ", 姓名=" + s.getName() +
                ", 学号=" + s.getNo() +
                ", 性别=" + (s.getGender() != null && s.getGender() == 1 ? "男" : "女") +
                (s.getClazzName() != null ? ", 班级=" + s.getClazzName() : "");
    }

}
