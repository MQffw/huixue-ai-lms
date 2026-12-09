package com.huixuetong.controller;

import com.huixuetong.mapper.EvaluationMapper;
import com.huixuetong.pojo.Result;
import com.huixuetong.security.annotation.RequiresRole;
import com.huixuetong.security.scope.ScopeHelper;
import com.huixuetong.utils.CurrentHolder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 评教分析：基于 hxt_evaluation 的维度均值、留言汇总与建议。
 * ADMIN 只看总体评分汇总（不含学生留言）；TEACHER 只看自己被评的数据与留言。
 */
@Tag(name = "评教分析", description = "维度均值 + 留言 + 改进建议")
@RestController
@RequestMapping("/evaluations")
@RequiredArgsConstructor
@RequiresRole(value = {"ADMIN", "TEACHER"}, description = "评教分析")
public class EvaluationController {

    private final EvaluationMapper evaluationMapper;
    private final ScopeHelper scopeHelper;

    @Operation(summary = "评教分析数据")
    @GetMapping("/analysis")
    public Result analysis() {
        Map<String, Object> result = new LinkedHashMap<>();
        if (scopeHelper.isAdmin()) {
            // 管理员只看总体评分汇总，学生留言仅对被评教师可见
            result.put("teacherSummary", evaluationMapper.teacherSummary());
            result.put("courseSummary", evaluationMapper.courseSummary());
            result.put("comments", List.of());
        } else {
            Integer empId = CurrentHolder.getId();
            result.put("teacherSummary", evaluationMapper.teacherSummaryByEmpId(empId));
            result.put("courseSummary", List.of());
            result.put("comments", evaluationMapper.commentsByTeacher(empId));
        }
        result.put("suggestions", buildSuggestions(
                scopeHelper.isAdmin() ? evaluationMapper.teacherSummary() : evaluationMapper.teacherSummaryByEmpId(CurrentHolder.getId())));
        return Result.success(result);
    }

    /** 基于维度均值生成简单改进建议（统计规则，不依赖 LLM） */
    private List<String> buildSuggestions(List<Map<String, Object>> summary) {
        if (summary == null || summary.isEmpty()) {
            return List.of("暂无足够评价数据，待学生提交评价后可生成建议。");
        }
        // 汇总所有被评老师的维度均值，找整体短板
        double[] sum = new double[5];
        int total = 0;
        for (Map<String, Object> m : summary) {
            sum[0] += num(m.get("dim1")); sum[1] += num(m.get("dim2")); sum[2] += num(m.get("dim3"));
            sum[3] += num(m.get("dim4")); sum[4] += num(m.get("dim5"));
            total++;
        }
        double[] avg = new double[5];
        for (int i = 0; i < 5; i++) avg[i] = total > 0 ? sum[i] / total : 0.0;

        int minIdx = 0;
        for (int i = 1; i < avg.length; i++) {
            if (avg[i] < avg[minIdx]) minIdx = i;
        }
        String[] names = {"教学态度", "教学能力", "课堂互动", "作业反馈", "总体满意度"};
        double overall = (avg[0] + avg[1] + avg[2] + avg[3] + avg[4]) / 5.0;
        return List.of(
                String.format("综合评价约 %.1f 分，其中「%s」维度相对薄弱（%.1f 分）。",
                        overall, names[minIdx], avg[minIdx]),
                "建议针对低分维度加强改进，并结合课堂教学实际持续优化。"
        );
    }

    private static double num(Object v) {
        return v instanceof Number n ? n.doubleValue() : 0.0;
    }
}
