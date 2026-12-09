package com.huixuetong.controller;

import com.huixuetong.security.annotation.RequiresRole;

import com.huixuetong.mapper.CourseScheduleMapper;
import com.huixuetong.pojo.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.StringJoiner;

/**
 * 课表查询（只读）
 * 排课规则由教务导入，本系统只提供查询，避免重复实现冲突检测/场地/教师时间等复杂规则。
 */
@Slf4j
@RestController
@RequestMapping("/schedules")
@Tag(name = "课表查询", description = "按班级/日期查询排课")
@RequiresRole(value = {"TEACHER"}, description = "课表")
public class CourseScheduleController {

    @Autowired
    private CourseScheduleMapper courseScheduleMapper;

    @Autowired
    private com.huixuetong.security.scope.ScopeHelper scopeHelper;

    @Autowired
    private com.huixuetong.mapper.EmpMapper empMapper;

    @Autowired
    private com.huixuetong.mapper.StudentMapper studentMapper;

    @Autowired
    private com.huixuetong.mapper.TermMapper termMapper;

    @Operation(summary = "按日期或班级查课表")
    @GetMapping
    public Result list(@RequestParam(required = false) Integer clazzId,
                       @RequestParam(required = false) String date) {
        LocalDate day = (date != null && !date.isEmpty()) ? LocalDate.parse(date) : LocalDate.now();
        if (clazzId != null) {
            if (!scopeHelper.canSeeClazz(clazzId)) {
                return Result.error(403, "无权查看该班级课表");
            }
            return Result.success(courseScheduleMapper.findByClazzIdAndDate(clazzId, day));
        }
        // 未指定班级：只有 ADMIN 看全校，教师看自己的课
        if (scopeHelper.isTeacher()) {
            return Result.success(courseScheduleMapper.findByTeacher(
                    com.huixuetong.utils.CurrentHolder.getId(), day, day));
        }
        return Result.success(courseScheduleMapper.findByDate(day));
    }

    @Operation(summary = "查询某班级全部课表")
    @GetMapping("/clazz/{clazzId}")
    public Result byClazz(@PathVariable Integer clazzId) {
        if (!scopeHelper.canSeeClazz(clazzId)) {
            return Result.error(403, "无权查看该班级课表");
        }
        return Result.success(courseScheduleMapper.findByClazzId(clazzId));
    }

    // ==================== 教师课表（排课结果的派生视图） ====================

    /**
     * 某教师的整周课表。week 传了只返回该教学周，不传返回整学期。
     * 教师本人只能看自己，管理员可看任意教师。
     */
    @Operation(summary = "教师课表", description = "按教学周过滤；教师本人只能查自己")
    @GetMapping("/teacher/{teacherId}")
    @RequiresRole(value = {"ADMIN", "TEACHER"}, description = "教师课表")
    public Result teacherTimetable(@PathVariable Integer teacherId,
                                   @RequestParam(required = false) Integer termId,
                                   @RequestParam(required = false) Integer week) {
        String role = com.huixuetong.utils.CurrentHolder.getRole();
        if ("TEACHER".equalsIgnoreCase(role)
                && !java.util.Objects.equals(teacherId, com.huixuetong.utils.CurrentHolder.getId())) {
            return Result.error(403, "只能查看自己的课表");
        }
        return Result.success(buildTeacherTimetable(teacherId, termId, week));
    }

    @Operation(summary = "我的课表（教师端）", description = "用登录身份直接查，只能教师调用")
    @GetMapping("/my")
    @RequiresRole(value = {"TEACHER"}, description = "我的课表")
    public Result myTimetable(@RequestParam(required = false) Integer termId,
                             @RequestParam(required = false) Integer week) {
        return Result.success(buildTeacherTimetable(com.huixuetong.utils.CurrentHolder.getId(), termId, week));
    }

    /**
     * 学生端「我的课表」：取本人班级的整学期周课表（按格子聚合）。
     * 与教师课表同一套结构（rows/cells/summary），前端可复用同一张网格。
     */
    @Operation(summary = "我的课表（学生端）", description = "按班级取整学期课表，按格子聚合周次")
    @GetMapping("/student/my")
    @RequiresRole(value = {"STUDENT"}, description = "我的课表")
    public Result myStudentTimetable(@RequestParam(required = false) Integer termId,
                                     @RequestParam(required = false) Integer week) {
        Integer sid = scopeHelper.currentStudentId();
        if (sid == null) {
            return Result.error(403, "只有学生账号可以查看本班课表");
        }
        com.huixuetong.pojo.Student student = studentMapper.getById(sid);
        if (student == null || student.getClazzId() == null) {
            return Result.error(400, "你的账号还没有绑定班级，请联系班主任");
        }
        com.huixuetong.pojo.HxtTerm term = termId == null ? termMapper.findCurrent() : termMapper.getById(termId);
        if (term == null) {
            return Result.error(400, "系统还没有设置当前学期");
        }
        java.time.LocalDate anchor = term.getBeginDate()
                .minusDays(term.getBeginDate().getDayOfWeek().getValue() - 1L);

        java.util.List<java.util.Map<String, Object>> rows = new java.util.ArrayList<>();
        for (com.huixuetong.pojo.CourseSchedule cs
                : courseScheduleMapper.findByClazzIdAndTerm(student.getClazzId(), term.getId())) {
            int w = (int) (java.time.temporal.ChronoUnit.DAYS.between(anchor, cs.getClassDate()) / 7) + 1;
            if (w < 1) {
                continue;
            }
            if (week != null && w != week) {
                continue;
            }
            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("clazz_id", cs.getClazzId());
            row.put("clazz_name", cs.getClazzName());
            row.put("course_id", cs.getCourseId());
            row.put("course_name", cs.getCourseName());
            row.put("teacher_name", cs.getTeacherName());
            row.put("day_idx", cs.getClassDate().getDayOfWeek().getValue() - 1);
            row.put("start_hm", cs.getStartTime() == null ? ""
                    : String.format("%02d:%02d", cs.getStartTime().getHour(), cs.getStartTime().getMinute()));
            row.put("room_name", cs.getRoom());
            row.put("week_no", w);
            rows.add(row);
        }

        java.util.Set<Object> courses = new java.util.HashSet<>();
        java.util.Map<Integer, Integer> weekLoad = new java.util.HashMap<>();
        int maxWeek = 0;
        for (java.util.Map<String, Object> r : rows) {
            courses.add(r.get("course_id"));
            int w = ((Number) r.get("week_no")).intValue();
            weekLoad.merge(w, 1, Integer::sum);
            maxWeek = Math.max(maxWeek, w);
        }
        int peak = weekLoad.values().stream().mapToInt(Integer::intValue).max().orElse(0);

        java.util.Map<String, Object> summary = new java.util.LinkedHashMap<>();
        summary.put("courseCount", courses.size());
        summary.put("clazzName", student.getClazzName());
        summary.put("sessionCount", rows.size());
        summary.put("peakWeekly", peak);
        summary.put("maxWeek", maxWeek);
        summary.put("weekLoad", weekLoad);

        java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("term", term);
        out.put("summary", summary);
        out.put("cells", groupCells(rows));
        return Result.success(out);
    }

    @Operation(summary = "教师列表", description = "教师课表页的下拉；带本学期课时概览")
    @GetMapping("/teachers")
    @RequiresRole(value = {"ADMIN", "TEACHER"}, description = "教师列表")
    public Result teachers() {
        java.util.List<java.util.Map<String, Object>> list = new java.util.ArrayList<>();
        for (com.huixuetong.pojo.Emp emp : empMapper.findAll()) {
            if (!"TEACHER".equalsIgnoreCase(emp.getRole())) {
                continue;
            }
            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("id", emp.getId());
            row.put("name", emp.getName());
            row.put("empNo", emp.getEmpNo());
            list.add(row);
        }
        return Result.success(list);
    }

    /**
     * 教师课时汇总列表：教师课表页先看这张表，点某个教师再展开其整周课表。
     * keyword 按姓名/工号模糊匹配，前端也可本地过滤，这里一并支持。
     */
    @Operation(summary = "教师课时汇总", description = "按学期统计每位教师的课程数、班级数、周课时、总课次")
    @GetMapping("/teacher-loads")
    @RequiresRole(value = {"ADMIN", "TEACHER"}, description = "教师课时汇总")
    public Result teacherLoads(@RequestParam(required = false) Integer termId,
                               @RequestParam(required = false) String keyword) {
        java.util.Map<Integer, java.util.Map<String, Object>> stat = new java.util.HashMap<>();
        for (java.util.Map<String, Object> r : courseScheduleMapper.teacherCourseSummary(termId)) {
            stat.put(((Number) r.get("teacher_id")).intValue(), r);
        }
        for (java.util.Map<String, Object> r : courseScheduleMapper.teacherLoadSummary(termId)) {
            java.util.Map<String, Object> row = stat.computeIfAbsent(
                    ((Number) r.get("teacher_id")).intValue(), k -> new java.util.HashMap<>());
            row.put("peak_weekly", r.get("peak_weekly"));
            row.put("session_count", r.get("session_count"));
        }

        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        java.util.List<java.util.Map<String, Object>> rows = new java.util.ArrayList<>();
        for (com.huixuetong.pojo.Emp emp : empMapper.findAll()) {
            if (!"TEACHER".equalsIgnoreCase(emp.getRole())) {
                continue;
            }
            String name = emp.getName() == null ? "" : emp.getName();
            String no = emp.getEmpNo() == null ? "" : emp.getEmpNo();
            if (!kw.isEmpty() && !name.toLowerCase().contains(kw) && !no.toLowerCase().contains(kw)) {
                continue;
            }
            java.util.Map<String, Object> s = stat.getOrDefault(emp.getId(), java.util.Map.of());
            int courseCount = num(s.get("course_count"));
            int clazzCount = num(s.get("clazz_count"));
            int sessionCount = num(s.get("session_count"));
            int peakWeekly = num(s.get("peak_weekly"));

            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("id", emp.getId());
            row.put("name", name);
            row.put("empNo", no);
            row.put("courseCount", courseCount);
            row.put("clazzCount", clazzCount);
            row.put("sessionCount", sessionCount);
            row.put("weeklySlots", peakWeekly);
            row.put("overLimit", peakWeekly > WORKLOAD_LIMIT);
            rows.add(row);
        }
        // 课时多的排前面，方便一眼看出谁超负荷
        rows.sort((a, b) -> Integer.compare((Integer) b.get("weeklySlots"), (Integer) a.get("weeklySlots")));

        java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("rows", rows);
        out.put("limit", WORKLOAD_LIMIT);
        out.put("total", rows.size());
        return Result.success(out);
    }

    private static int num(Object v) {
        return v instanceof Number n ? n.intValue() : 0;
    }

    private java.util.Map<String, Object> buildTeacherTimetable(Integer teacherId, Integer termId, Integer week) {
        java.util.List<java.util.Map<String, Object>> rows =
                courseScheduleMapper.findTeacherTimetable(teacherId, termId, week);
        // 概览按整学期算（不受 week 过滤影响），便于展示工作量
        java.util.List<java.util.Map<String, Object>> all =
                week == null ? rows : courseScheduleMapper.findTeacherTimetable(teacherId, termId, null);

        java.util.Map<Integer, Integer> weekLoad = new java.util.HashMap<>();
        java.util.Set<Object> courses = new java.util.HashSet<>();
        java.util.Set<Object> classes = new java.util.HashSet<>();
        int maxWeek = 0;
        for (java.util.Map<String, Object> r : all) {
            int w = ((Number) r.getOrDefault("week_no", 0)).intValue();
            weekLoad.merge(w, 1, Integer::sum);
            maxWeek = Math.max(maxWeek, w);
            courses.add(r.get("course_id"));
            classes.add(r.get("clazz_id"));
        }
        int peak = weekLoad.values().stream().mapToInt(Integer::intValue).max().orElse(0);

        java.util.Map<String, Object> summary = new java.util.LinkedHashMap<>();
        summary.put("courseCount", courses.size());
        summary.put("clazzCount", classes.size());
        summary.put("sessionCount", all.size());
        summary.put("peakWeekly", peak);
        summary.put("maxWeek", maxWeek);
        summary.put("weekLoad", weekLoad);
        summary.put("overLimit", peak > WORKLOAD_LIMIT);

        java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("rows", rows);
        // 课表格子：把一个班在同一星期同一节次的若干周次合成一条，避免一个格子堆十几行
        out.put("cells", groupCells(rows));
        out.put("summary", summary);
        out.put("limit", WORKLOAD_LIMIT);
        return out;
    }

    /**
     * 把「逐周一行」的排课压成「一格一条」：
     * 聚合键 = 班级 + 课程 + 星期 + 开始时间 + 教室，周次再压缩成区间（含单/双周）。
     */
    private java.util.List<java.util.Map<String, Object>> groupCells(java.util.List<java.util.Map<String, Object>> rows) {
        java.util.Map<String, java.util.Map<String, Object>> buckets = new java.util.LinkedHashMap<>();
        java.util.Map<String, java.util.TreeSet<Integer>> weeksOf = new java.util.HashMap<>();
        for (java.util.Map<String, Object> r : rows) {
            String key = r.get("clazz_id") + "|" + r.get("course_id") + "|" + r.get("day_idx")
                    + "|" + r.get("start_hm") + "|" + r.get("room_name");
            java.util.Map<String, Object> cell = buckets.get(key);
            if (cell == null) {
                cell = new java.util.LinkedHashMap<>();
                cell.put("clazzId", r.get("clazz_id"));
                cell.put("clazzName", r.get("clazz_name"));
                cell.put("courseId", r.get("course_id"));
                cell.put("courseName", r.get("course_name"));
                cell.put("teacherName", r.get("teacher_name"));
                cell.put("dayIdx", r.get("day_idx"));
                cell.put("startHm", r.get("start_hm"));
                cell.put("roomName", r.get("room_name"));
                buckets.put(key, cell);
                weeksOf.put(key, new java.util.TreeSet<>());
            }
            Object w = r.get("week_no");
            if (w instanceof Number n) {
                weeksOf.get(key).add(n.intValue());
            }
        }
        java.util.List<java.util.Map<String, Object>> cells = new java.util.ArrayList<>(buckets.values());
        for (java.util.Map.Entry<String, java.util.Map<String, Object>> e : buckets.entrySet()) {
            java.util.TreeSet<Integer> weeks = weeksOf.get(e.getKey());
            if (weeks.isEmpty()) {
                continue;
            }
            int from = weeks.first();
            int to = weeks.last();
            e.getValue().put("weekFrom", from);
            e.getValue().put("weekTo", to);
            e.getValue().put("weekCount", weeks.size());
            e.getValue().put("weekLabel", weekLabel(weeks, from, to));
        }
        // 按星期、节次排，前端渲染顺序稳定
        cells.sort((a, b) -> {
            int d = Integer.compare(((Number) a.get("dayIdx")).intValue(), ((Number) b.get("dayIdx")).intValue());
            return d != 0 ? d : ((String) a.get("startHm")).compareTo((String) b.get("startHm"));
        });
        return cells;
    }

    /** 周次文案：第 5 周 / 第 3-17 周(单) / 第 4-18 周(双) / 第 3,5,7 周 */
    private String weekLabel(java.util.TreeSet<Integer> weeks, int from, int to) {
        if (from == to) {
            return "第 " + from + " 周";
        }
        boolean allOdd = weeks.stream().allMatch(w -> w % 2 == 1);
        boolean allEven = weeks.stream().allMatch(w -> w % 2 == 0);
        int halfSpan = (to - from) / 2 + 1;
        if (allOdd && weeks.size() == halfSpan) {
            return "第 " + from + "-" + to + " 周(单)";
        }
        if (allEven && weeks.size() == halfSpan) {
            return "第 " + from + "-" + to + " 周(双)";
        }
        if (weeks.size() == to - from + 1) {
            return "第 " + from + "-" + to + " 周";
        }
        StringJoiner sj = new StringJoiner(",");
        int i = 0;
        for (Integer w : weeks) {
            if (i++ >= 6) {
                sj.add("…");
                break;
            }
            sj.add(String.valueOf(w));
        }
        return "第 " + sj + " 周";
    }

    /** 教师每周课时上限（体检与教师课表共用的软阈值） */
    private static final int WORKLOAD_LIMIT = 12;
}
