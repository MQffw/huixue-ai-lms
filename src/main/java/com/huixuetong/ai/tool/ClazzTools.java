package com.huixuetong.ai.tool;

import com.huixuetong.mapper.ClazzMapper;
import com.huixuetong.pojo.Clazz;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 班级域 Tool（2 个）
 */
@Component
public class ClazzTools {

    @Autowired
    private ClazzMapper clazzMapper;

    @Autowired
    private com.huixuetong.security.scope.ScopeHelper scopeHelper;

    /**
     * 查所有班级列表
     */
    @Tool(description = """
            查询所有班级列表。无参数。
            返回：每行一个班级，ID=.., 班级名称=.., 教室=.., 班主任=.., 学科=.., 开课日期=.., 结课日期=..
            """)
    public String listAllClazz() {
        if (scopeHelper.isStudent()) {
            java.util.List<Integer> mine = scopeHelper.visibleClazzIds();
            if (mine == null || mine.isEmpty()) return "你还没有分配班级";
            Clazz c = clazzMapper.getById(mine.get(0));
            return c == null ? "未找到你的班级" : formatClazz(c);
        }
        List<Clazz> list = clazzMapper.listAll();
        if (list.isEmpty()) return "暂无班级数据";
        return "共" + list.size() + "个班级：\n" +
                list.stream().map(this::formatClazz).reduce((a, b) -> a + "\n---\n" + b).orElse("");
    }

    /**
     * 按班级 ID 查询班级详情
     */
    @Tool(description = """
            按班级ID查询单个班级详情。
            参数：clazzId（整数，必填）
            返回：ID=.., 班级名称=.., 教室=.., 班主任=.., 学科=.., 开课/结课日期
            """)
    public String getClazzById(Integer clazzId) {
        if (!scopeHelper.canSeeClazz(clazzId)) return "该班级不在你的范围内";
        Clazz c = clazzMapper.getById(clazzId);
        if (c == null) return "未找到ID为" + clazzId + "的班级";
        return formatClazz(c);
    }

    private String formatClazz(Clazz c) {
        return "ID=" + c.getId() +
                ", 班级名称=" + c.getName() +
                ", 教室=" + c.getRoom() +
                (c.getMasterName() != null ? ", 班主任=" + c.getMasterName() : "") +
                ", 学科=" + formatSubject(c.getSubject()) +
                ", 开课日期=" + c.getBeginDate() +
                ", 结课日期=" + c.getEndDate();
    }

    private String formatSubject(Integer subject) {
        if (subject == null) return "未知";
        return switch (subject) {
            case 1 -> "Java";
            case 2 -> "前端";
            case 3 -> "大数据";
            case 4 -> "Python";
            case 5 -> "Go";
            case 6 -> "嵌入式";
            default -> "未知";
        };
    }
}
