package com.huixuetong.controller;

import com.huixuetong.mapper.AttendanceMapper;
import com.huixuetong.mapper.CourseScheduleMapper;
import com.huixuetong.mapper.EvaluationMapper;
import com.huixuetong.mapper.WarningMapper;
import com.huixuetong.mapper.ScoreMapper;
import com.huixuetong.mapper.StudentMapper;
import com.huixuetong.pojo.Attendance;
import com.huixuetong.pojo.Evaluation;
import com.huixuetong.pojo.Score;
import com.huixuetong.pojo.Student;
import com.huixuetong.pojo.dto.LeaveApplyRequest;
import com.huixuetong.pojo.Result;
import com.huixuetong.security.annotation.RequiresRole;
import com.huixuetong.service.LeaveService;
import com.huixuetong.utils.CurrentHolder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 学生门户：只查本人数据，studentId 一律取登录态，忽略前端传参
 */
@Tag(name = "学生门户", description = "学业查询：成绩/考勤/课表/请假/评价")
@Slf4j
@RestController
@RequestMapping("/me")
@RequiredArgsConstructor
@RequiresRole(value = {"STUDENT"}, description = "学生门户")
public class MeController {

    private final StudentMapper studentMapper;
    private final ScoreMapper scoreMapper;
    private final AttendanceMapper attendanceMapper;
    private final CourseScheduleMapper scheduleMapper;
    private final EvaluationMapper evaluationMapper;
    private final LeaveService leaveService;
    private final WarningMapper warningMapper;
    private final com.huixuetong.service.ProgramService programService;

    @Operation(summary = "我的基本信息")
    @GetMapping("/profile")
    public Result profile() {
        Student student = studentMapper.getById(CurrentHolder.getId());
        if (student == null) {
            return Result.error(404, "学员信息不存在");
        }
        student.setPassword(null);
        return Result.success(student);
    }

    @Operation(summary = "我的成绩")
    @GetMapping("/scores")
    public Result scores() {
        List<Score> list = scoreMapper.findByStudentId(CurrentHolder.getId());
        return Result.success(list);
    }

    @Operation(summary = "我的考勤")
    @GetMapping("/attendance")
    public Result attendance(@RequestParam(required = false) String start,
                             @RequestParam(required = false) String end) {
        LocalDate startDate = (start != null && !start.isEmpty()) ? LocalDate.parse(start) : null;
        LocalDate endDate = (end != null && !end.isEmpty()) ? LocalDate.parse(end) : null;
        List<Attendance> list = attendanceMapper.findByStudentId(CurrentHolder.getId());
        List<Attendance> filtered = list.stream()
                .filter(a -> startDate == null || !a.getAttendDate().isBefore(startDate))
                .filter(a -> endDate == null || !a.getAttendDate().isAfter(endDate))
                .toList();
        return Result.success(filtered);
    }

    @Operation(summary = "我的课表")
    @GetMapping("/schedule")
    public Result schedule(@RequestParam(required = false) String begin,
                           @RequestParam(required = false) String end) {
        Student student = studentMapper.getById(CurrentHolder.getId());
        if (student == null || student.getClazzId() == null) {
            return Result.success(List.of());
        }
        // 默认不限日期，返回该班全部课表；前端可按区间筛选
        LocalDate beginDate = (begin != null && !begin.isEmpty()) ? LocalDate.parse(begin) : null;
        LocalDate endDate = (end != null && !end.isEmpty()) ? LocalDate.parse(end) : null;
        return Result.success(scheduleMapper.findByClazzBetween(student.getClazzId(), beginDate, endDate));
    }

    @Operation(summary = "我的培养方案", description = "按学期分组，标出已修/在读/未修")
    @GetMapping("/program")
    public Result program() {
        return Result.success(programService.studentProgram(CurrentHolder.getId()));
    }

    @Operation(summary = "我的请假记录")
    @GetMapping("/leaves")
    public Result leaves() {
        return Result.success(leaveService.myLeaves(CurrentHolder.getId()));
    }

    @Operation(summary = "我的请假详情（含审批链路）")
    @GetMapping("/leaves/{id}")
    public Result leaveDetail(@PathVariable Integer id) {
        return Result.success(leaveService.myLeaveDetail(CurrentHolder.getId(), id));
    }

    @Operation(summary = "提交请假申请")
    @PostMapping("/leaves")
    public Result applyLeave(@RequestBody LeaveApplyRequest request) {
        leaveService.apply(CurrentHolder.getId(), request);
        return Result.success();
    }

    @Operation(summary = "可评价的课程与教师")
    @GetMapping("/evaluable")
    public Result evaluable() {
        Student student = studentMapper.getById(CurrentHolder.getId());
        if (student == null || student.getClazzId() == null) {
            return Result.success(List.of());
        }
        List<Map<String, Object>> items = scheduleMapper.findEvaluableItems(student.getClazzId());

        // 标记已评价，前端据此显示"已评/待评"
        Set<String> done = evaluationMapper.findByStudent(CurrentHolder.getId()).stream()
                .map(e -> key(e.getEvalType(), e.getCourseId(), e.getTeacherId()))
                .collect(Collectors.toSet());
        for (Map<String, Object> item : items) {
            Integer courseId = toInt(item.get("courseId"));
            Integer teacherId = toInt(item.get("teacherId"));
            item.put("courseRated", done.contains(key(1, courseId, null)));
            item.put("teacherRated", done.contains(key(2, null, teacherId)));
        }
        return Result.success(items);
    }

    @Operation(summary = "我提交过的评价")
    @GetMapping("/evaluations")
    public Result evaluations() {
        return Result.success(evaluationMapper.findByStudent(CurrentHolder.getId()));
    }

    @Operation(summary = "提交课程/教师评价")
    @PostMapping("/evaluations")
    public Result submitEvaluation(@RequestBody Evaluation evaluation) {
        if (evaluation.getEvalType() == null || (evaluation.getEvalType() != 1 && evaluation.getEvalType() != 2)) {
            return Result.error(400, "评价类型只能是 1 课程 / 2 教师");
        }
        Student student = studentMapper.getById(CurrentHolder.getId());
        if (student == null || student.getClazzId() == null) {
            return Result.error(400, "未分配班级，无法评价");
        }
        for (Integer dim : List.of(
                nvl(evaluation.getDim1()), nvl(evaluation.getDim2()), nvl(evaluation.getDim3()),
                nvl(evaluation.getDim4()), nvl(evaluation.getDim5()))) {
            if (dim < 1 || dim > 5) {
                return Result.error(400, "评分必须在 1-5 之间");
            }
        }

        evaluation.setStudentId(CurrentHolder.getId());
        evaluation.setClazzId(student.getClazzId());
        if (evaluation.getTerm() == null || evaluation.getTerm().isEmpty()) {
            evaluation.setTerm(currentTerm());
        }
        evaluationMapper.upsert(evaluation);
        return Result.success();
    }

    private String currentTerm() {
        LocalDate now = LocalDate.now();
        return now.getYear() + (now.getMonthValue() >= 8 ? "秋" : "春");
    }

    private String key(Integer type, Integer courseId, Integer teacherId) {
        return type + ":" + (courseId == null ? "" : courseId) + ":" + (teacherId == null ? "" : teacherId);
    }

    private Integer toInt(Object v) {
        return v instanceof Number n ? n.intValue() : null;
    }

    private int nvl(Integer v) {
        return v == null ? 0 : v;
    }

    @Operation(summary = "我的学业预警")
    @GetMapping("/warnings")
    public Result myWarnings() {
        return Result.success(warningMapper.findByStudent(CurrentHolder.getId()));
    }
}
