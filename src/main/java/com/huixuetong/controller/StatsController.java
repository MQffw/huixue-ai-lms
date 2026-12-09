package com.huixuetong.controller;

import com.huixuetong.mapper.CourseScheduleMapper;
import com.huixuetong.mapper.EmpMapper;
import com.huixuetong.mapper.StatsMapper;
import com.huixuetong.mapper.TermMapper;
import com.huixuetong.pojo.Emp;
import com.huixuetong.pojo.HxtTerm;
import com.huixuetong.pojo.Result;
import com.huixuetong.security.annotation.RequiresRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据看板：一次返回全部主题的图表数据，前端切换 tab 不再请求。
 * 只做「读 + 聚合」，不落库。
 */
@Tag(name = "数据看板", description = "教务总览、排课运行、学业质量、教学资源、平台使用")
@RestController
@RequestMapping("/stats")
@RequiredArgsConstructor
@RequiresRole(value = {"ADMIN"}, description = "数据看板")
public class StatsController {

    private final StatsMapper statsMapper;
    private final CourseScheduleMapper courseScheduleMapper;
    private final EmpMapper empMapper;
    private final TermMapper termMapper;

    /** 一个班一学期的节课上限：5 天 × 4 大节 */
    private static final int SLOT_CAPACITY = 20;
    /** 教师周课时软上限，与一键排课体检保持一致 */
    private static final int WORKLOAD_LIMIT = 12;

    @Operation(summary = "看板数据", description = "不传 termId 用当前学期")
    @GetMapping("/dashboard")
    public Result dashboard(@RequestParam(required = false) Integer termId) {
        HxtTerm term = termId == null ? termMapper.findCurrent() : termMapper.getById(termId);
        Integer tid = term == null ? termId : term.getId();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("term", term);
        out.put("overview", overview(tid));
        out.put("schedule", schedule(tid));
        out.put("score", score());
        out.put("resource", resource(tid));
        out.put("platform", platform());
        return Result.success(out);
    }

    // ==================== 总览 ====================

    private Map<String, Object> overview(Integer termId) {
        List<Map<String, Object>> clazzSlots = statsMapper.clazzWeeklySlots(termId);
        List<Map<String, Object>> weekSessions = statsMapper.sessionsByWeek(termId);

        int scores = statsMapper.countScores();
        int pass = statsMapper.countPassScores();

        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("studentCount", statsMapper.countStudents());
        kpi.put("clazzCount", statsMapper.countClazzes());
        kpi.put("teacherCount", statsMapper.countTeachers());
        kpi.put("courseCount", statsMapper.countCourses());
        kpi.put("scheduledPairs", statsMapper.countScheduledPairs(termId));
        kpi.put("passRate", scores == 0 ? 0 : Math.round(pass * 1000.0 / scores) / 1000.0);
        kpi.put("warningStudents", statsMapper.countWarningStudents());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("kpi", kpi);
        m.put("clazzSlots", clazzSlots);
        m.put("weekSessions", weekSessions);
        return m;
    }

    // ==================== 排课运行 ====================

    private Map<String, Object> schedule(Integer termId) {
        // 教师周课时 TOP10：复用教师课表的聚合查询，再配姓名
        Map<Integer, String> nameById = new HashMap<>();
        for (Emp e : empMapper.findAll()) {
            nameById.put(e.getId(), e.getName());
        }
        List<Map<String, Object>> loads = courseScheduleMapper.teacherLoadSummary(termId);
        List<Map<String, Object>> teacherTop = new ArrayList<>();
        int low = 0;
        int normal = 0;
        int over = 0;
        for (Map<String, Object> r : loads) {
            int id = num(r.get("teacher_id"));
            int peak = num(r.get("peak_weekly"));
            if (peak <= 0) {
                continue;
            }
            if (peak < 8) {
                low++;
            } else if (peak <= WORKLOAD_LIMIT) {
                normal++;
            } else {
                over++;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", nameById.getOrDefault(id, "教师" + id));
            row.put("slots", peak);
            row.put("over", peak > WORKLOAD_LIMIT);
            teacherTop.add(row);
        }
        teacherTop.sort(Comparator.comparingInt((Map<String, Object> r) -> (Integer) r.get("slots")).reversed());
        List<Map<String, Object>> top10 = teacherTop.size() > 10 ? teacherTop.subList(0, 10) : teacherTop;

        // 单双周占比：同一 (班级,课程) 若周次基本全覆盖算全周，否则看是否全是奇数周
        int all = 0;
        int odd = 0;
        int even = 0;
        for (Map<String, Object> r : statsMapper.courseWeekSpan(termId)) {
            int from = num(r.get("week_from"));
            int to = num(r.get("week_to"));
            int weekCnt = num(r.get("week_cnt"));
            int oddWeeks = num(r.get("odd_weeks"));
            int span = to - from + 1;
            if (weekCnt >= span * 0.9) {
                all++;
            } else if (oddWeeks == weekCnt) {
                odd++;
            } else {
                even++;
            }
        }

        // 班级课表饱满度
        List<Map<String, Object>> clazzFill = new ArrayList<>();
        for (Map<String, Object> r : statsMapper.clazzWeeklySlots(termId)) {
            int slots = num(r.get("slots"));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", r.get("name"));
            row.put("slots", slots);
            row.put("rate", Math.min(1.0, Math.round(slots * 100.0 / SLOT_CAPACITY) / 100.0));
            clazzFill.add(row);
        }

        Map<String, Object> loadBuckets = new LinkedHashMap<>();
        loadBuckets.put("low", low);
        loadBuckets.put("normal", normal);
        loadBuckets.put("over", over);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("teacherTop", top10);
        m.put("heat", statsMapper.slotHeat(termId));
        m.put("parity", Map.of("all", all, "odd", odd, "even", even));
        m.put("clazzFill", clazzFill);
        m.put("loadBuckets", loadBuckets);
        m.put("workloadLimit", WORKLOAD_LIMIT);
        return m;
    }

    // ==================== 学业质量 ====================

    private Map<String, Object> score() {
        // 分数段补齐固定顺序，避免缺档时柱子错位
        Map<String, Integer> got = new HashMap<>();
        for (Map<String, Object> r : statsMapper.scoreBands()) {
            got.put(String.valueOf(r.get("band")), num(r.get("cnt")));
        }
        List<Map<String, Object>> bands = new ArrayList<>();
        for (String label : List.of("0-59", "60-69", "70-79", "80-89", "90-100")) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", label);
            row.put("value", got.getOrDefault(label, 0));
            bands.add(row);
        }

        List<Map<String, Object>> coursePass = new ArrayList<>();
        for (Map<String, Object> r : statsMapper.coursePassRate()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", r.get("name"));
            row.put("total", num(r.get("total")));
            double rate = r.get("pass_rate") instanceof Number n ? n.doubleValue() : 0;
            row.put("rate", Math.round(rate * 1000) / 10.0);
            coursePass.add(row);
        }
        if (coursePass.size() > 8) {
            coursePass = coursePass.subList(0, 8);
        }

        List<Map<String, Object>> clazzAvg = new ArrayList<>();
        for (Map<String, Object> r : statsMapper.clazzAvgScore()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", r.get("name"));
            row.put("value", r.get("avg_score"));
            clazzAvg.add(row);
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("bands", bands);
        m.put("coursePass", coursePass);
        m.put("clazzAvg", clazzAvg);
        return m;
    }

    // ==================== 教学资源 ====================

    private Map<String, Object> resource(Integer termId) {
        List<Map<String, Object>> seatFit = new ArrayList<>();
        for (Map<String, Object> r : statsMapper.clazzSeatFit()) {
            int students = num(r.get("students"));
            int capacity = num(r.get("capacity"));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("clazz", r.get("clazz"));
            row.put("room", r.get("room") == null ? "未分配" : r.get("room"));
            row.put("students", students);
            row.put("capacity", capacity);
            // 教室坐不下（容量 < 人数）时标红
            row.put("short", capacity > 0 && students > capacity);
            seatFit.add(row);
        }

        Map<String, Object> typeLabels = Map.of("1", "普通教室", "2", "机房", "3", "实验室", "4", "阶梯教室");
        List<Map<String, Object>> roomTypes = new ArrayList<>();
        for (Map<String, Object> r : statsMapper.roomTypes()) {
            Map<String, Object> row = new LinkedHashMap<>();
            String key = String.valueOf(num(r.get("type")));
            row.put("name", typeLabels.getOrDefault(key, "其他"));
            row.put("value", num(r.get("cnt")));
            roomTypes.add(row);
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("seatFit", seatFit);
        m.put("roomTypes", roomTypes);
        return m;
    }

    // ==================== 平台使用 ====================

    private Map<String, Object> platform() {
        List<Map<String, Object>> opTypes = new ArrayList<>();
        for (Map<String, Object> r : statsMapper.operationTypes()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", r.get("type"));
            row.put("value", num(r.get("cnt")));
            opTypes.add(row);
        }

        List<Map<String, Object>> hours = new ArrayList<>();
        for (Map<String, Object> r : statsMapper.activeHours()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("day", num(r.get("day")));
            row.put("hour", num(r.get("hour")));
            row.put("value", num(r.get("cnt")));
            hours.add(row);
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("opTypes", opTypes);
        m.put("activeHours", hours);
        return m;
    }

    private static int num(Object v) {
        return v instanceof Number n ? n.intValue() : 0;
    }
}
