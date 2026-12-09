package com.huixuetong.controller;

import com.huixuetong.ai.report.StudyReportService;
import com.huixuetong.exception.ForbiddenException;
import com.huixuetong.mapper.CourseMapper;
import com.huixuetong.mapper.ReportMapper;
import com.huixuetong.pojo.Course;
import com.huixuetong.pojo.HxtReport;
import com.huixuetong.pojo.Result;
import com.huixuetong.security.annotation.RequiresRole;
import com.huixuetong.security.scope.ScopeHelper;
import com.huixuetong.utils.CurrentHolder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 学情分析报告：生成（AI）+ 历史 + docx 导出
 * <p>
 * 仅教师可用（管理员无业务视角，不提供入口）。
 * 数据范围（两条授权边）：
 * <ul>
 *   <li>班级报告 / 个人报告：只有班主任（辅导员）能生成与查看，因为内容含该班全科成绩</li>
 *   <li>课程报告：课程负责人，或该课在某个班由我任教</li>
 * </ul>
 * 生成 / 列表 / 详情 / 导出四处统一校验。
 */
@Tag(name = "学情报告", description = "班级/课程/个人报告生成与导出")
@RestController
@RequestMapping("/reports")
@RequiredArgsConstructor
@RequiresRole(value = {"TEACHER"}, description = "学情分析报告")
public class StudyReportController {

    private static final int TYPE_CLAZZ = 1;
    private static final int TYPE_COURSE = 2;
    private static final int TYPE_STUDENT = 3;

    private final StudyReportService reportService;
    private final ReportMapper reportMapper;
    private final CourseMapper courseMapper;
    private final com.huixuetong.mapper.StudentMapper studentMapper;
    private final com.huixuetong.mapper.CourseScheduleMapper scheduleMapper;
    private final ScopeHelper scopeHelper;

    @Operation(summary = "生成报告", description = "reportType: 1班级 2课程 3个人")
    @PostMapping("/generate")
    public Result generate(@RequestBody Map<String, Object> body) {
        Integer reportType = body.get("reportType") instanceof Number n ? n.intValue() : null;
        Integer targetId = body.get("targetId") instanceof Number n ? n.intValue() : null;
        if (reportType == null || targetId == null) {
            return Result.error("reportType 和 targetId 不能为空");
        }
        assertVisible(reportType, targetId);
        try {
            HxtReport r = reportService.generate(reportType, targetId, CurrentHolder.getId());
            return Result.success(r.getId());
        } catch (IllegalArgumentException e) {
            return Result.error(e.getMessage());
        }
    }

    @Operation(summary = "报告列表", description = "按数据范围过滤，教师看不到范围外的报告")
    @GetMapping
    public Result list(@RequestParam(required = false) Integer reportType,
                       @RequestParam(required = false) Integer targetId) {
        List<HxtReport> all = reportMapper.list(reportType, targetId);
        List<HxtReport> visible = all.stream()
                .filter(r -> canSee(r.getReportType(), r.getTargetId()))
                .toList();
        return Result.success(visible);
    }

    @Operation(summary = "报告详情")
    @GetMapping("/{id}")
    public Result detail(@PathVariable Integer id) {
        HxtReport r = reportMapper.findById(id);
        if (r == null) {
            return Result.error(404, "报告不存在");
        }
        assertVisible(r.getReportType(), r.getTargetId());
        return Result.success(r);
    }

    @Operation(summary = "导出 docx")
    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable Integer id) {
        HxtReport r = reportMapper.findById(id);
        if (r == null) {
            return ResponseEntity.notFound().build();
        }
        assertVisible(r.getReportType(), r.getTargetId());
        byte[] bytes = reportService.exportDocx(r);
        String filename = URLEncoder.encode(r.getTitle() + ".docx", StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(bytes);
    }

    // ==================== 数据范围 ====================

    private void assertVisible(Integer reportType, Integer targetId) {
        if (!canSee(reportType, targetId)) {
            throw new ForbiddenException("只能查看本班/本人负责范围内的学情报告");
        }
    }

    private boolean canSee(Integer reportType, Integer targetId) {
        if (reportType == null || targetId == null) {
            return false;
        }
        if (scopeHelper.isAdmin()) {
            return true;
        }
        return switch (reportType) {
            // 班级报告含全科成绩：只有班主任（辅导员）能生成/查看
            case TYPE_CLAZZ -> scopeHelper.masterOf(targetId);
            // 个人报告同理，按该生所在班判断带班关系
            case TYPE_STUDENT -> {
                com.huixuetong.pojo.Student stu = studentMapper.getById(targetId);
                yield stu != null && scopeHelper.masterOf(stu.getClazzId());
            }
            // 课程报告：课程负责人，或这门课在某个班由我任教
            case TYPE_COURSE -> canSeeCourse(targetId);
            default -> false;
        };
    }

    /** 课程报告：课程负责人本人，或这门课在任意班由我任教（任课边） */
    private boolean canSeeCourse(Integer courseId) {
        Course course = courseMapper.getById(courseId);
        if (course == null) {
            return false;
        }
        if (course.getTeacherId() != null && course.getTeacherId().equals(CurrentHolder.getId())) {
            return true;
        }
        Integer uid = CurrentHolder.getId();
        return uid != null && scheduleMapper.countTeacherOfCourse(uid, courseId) > 0;
    }
}
