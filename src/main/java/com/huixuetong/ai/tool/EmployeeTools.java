package com.huixuetong.ai.tool;

import com.huixuetong.mapper.EmpMapper;
import com.huixuetong.pojo.Emp;
import com.huixuetong.pojo.EmpQueryParam;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 员工域 Tool（5 个）
 */
@Component
public class EmployeeTools {

    @Autowired
    private EmpMapper empMapper;

    @Autowired
    private com.huixuetong.security.scope.ScopeHelper scopeHelper;

    /**
     * 按员工 ID 查询详情
     */
    @Tool(description = """
            按员工ID查询单个员工详情。
            参数：empId（正整数，与 student.id 不同源）
            返回：ID=.., 工号=.., 姓名=.., 性别=男/女, 职位=讲师/...
            边界：未找到返回 "未找到ID为X的员工"
            """)
    public String getEmpById(Integer empId) {
        if (scopeHelper.isStudent()) return "学生账号无权查询教师信息";
        Emp e = empMapper.getById(empId);
        if (e == null) return "未找到ID为" + empId + "的员工";
        return formatEmp(e);
    }

    /**
     * 按姓名模糊搜索员工
     */
    @Tool(description = """
            按姓名模糊搜索员工（LIKE %name%）。
            参数：name（至少1字符）
            返回：最多100条，每条一行 KV 用 --- 分隔；无结果返回 "未找到姓名包含「X」的员工"
            """)
    public String findEmpsByName(String name) {
        if (scopeHelper.isStudent()) return "学生账号无权查询教师信息";
        EmpQueryParam param = new EmpQueryParam();
        param.setName(name);
        param.setPageSize(100);
        List<Emp> list = empMapper.pageList(param);
        if (list.isEmpty()) return "未找到姓名包含「" + name + "」的员工";
        return list.stream().map(this::formatEmp).collect(Collectors.joining("\n---\n"));
    }

    /**
     * 查所有员工列表
     */
    @Tool(description = """
            查询所有员工列表（无参数，建议仅在需要全量时使用）。
            返回："共N名员工：" + 每条一行 KV
            """)
    public String listAllEmps() {
        if (scopeHelper.isStudent()) return "学生账号无权查询教师信息";
        List<Emp> list = empMapper.findAll();
        if (list.isEmpty()) return "暂无员工数据";
        return "共" + list.size() + "名员工：\n" +
                list.stream().map(this::formatEmp).collect(Collectors.joining("\n---\n"));
    }

    /**
     * 按职位统计员工人数
     */
    @Tool(description = """
            按职位统计员工人数分布（GROUP BY job）。
            无参数。
            返回：每行 "职位名: N人"（班主任/讲师/学工主管/教研主管/咨询师）
            """)
    public String countEmpsByJob() {
        if (scopeHelper.isStudent()) return "学生账号无权查询教师信息";
        List<Map<String, Object>> data = empMapper.countEmpJobData();
        if (data.isEmpty()) return "暂无员工职位统计数据";
        StringBuilder sb = new StringBuilder("各职位员工人数：\n");
        for (Map<String, Object> row : data) {
            sb.append(row.get("pos")).append(": ").append(row.get("num")).append("人\n");
        }
        return sb.toString();
    }

    /**
     * 按性别统计员工人数
     */
    @Tool(description = """
            按性别统计员工人数分布（GROUP BY gender）。
            无参数。
            返回：每行 "男: N人" / "女: N人"
            """)
    public String countEmpsByGender() {
        if (scopeHelper.isStudent()) return "学生账号无权查询教师信息";
        List<Map<String, Object>> data = empMapper.countEmpGenderData();
        if (data.isEmpty()) return "暂无员工性别统计数据";
        StringBuilder sb = new StringBuilder("员工性别分布：\n");
        for (Map<String, Object> row : data) {
            sb.append(row.get("pos")).append(": ").append(row.get("num")).append("人\n");
        }
        return sb.toString();
    }

    private String formatEmp(Emp e) {
        return "ID=" + e.getId() +
                ", 工号=" + e.getEmpNo() +
                ", 姓名=" + e.getName() +
                ", 性别=" + (e.getGender() != null && e.getGender() == 1 ? "男" : "女") +
                ", 职位=" + formatJob(e.getJob());
    }

    private String formatJob(Integer job) {
        if (job == null) return "未知";
        return switch (job) {
            case 1 -> "班主任";
            case 2 -> "讲师";
            case 3 -> "学工主管";
            case 4 -> "教研主管";
            case 5 -> "咨询师";
            default -> "未知";
        };
    }
}
