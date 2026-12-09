package com.huixuetong.service.impl;

import com.huixuetong.ai.schedule.SchedulePlan;
import com.huixuetong.ai.schedule.SchedulePrecheck;
import com.huixuetong.ai.schedule.ScheduleResult;
import com.huixuetong.ai.schedule.ScheduleSolver;
import com.huixuetong.ai.schedule.SlotInference;
import com.huixuetong.mapper.ClazzMapper;
import com.huixuetong.mapper.CourseMapper;
import com.huixuetong.mapper.CourseScheduleMapper;
import com.huixuetong.mapper.ProgramCourseMapper;
import com.huixuetong.mapper.TermMapper;
import com.huixuetong.pojo.Clazz;
import com.huixuetong.pojo.CourseSchedule;
import com.huixuetong.pojo.HxtProgramCourse;
import com.huixuetong.pojo.HxtRoom;
import com.huixuetong.pojo.HxtTerm;
import com.huixuetong.pojo.dto.AutoPlanRequest;
import com.huixuetong.service.SchedulePlanService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;

@Slf4j
@Service
@RequiredArgsConstructor
public class SchedulePlanServiceImpl implements SchedulePlanService {

    /** 四个大节对应的起止时间，索引即 slotOfDay */
    private static final LocalTime[][] SLOT_TIMES = {
            {LocalTime.of(8, 0), LocalTime.of(9, 40)},
            {LocalTime.of(10, 0), LocalTime.of(11, 40)},
            {LocalTime.of(14, 0), LocalTime.of(15, 40)},
            {LocalTime.of(16, 0), LocalTime.of(17, 40)}
    };

    /** 单条 SQL 批量写入上限，避免超 max_allowed_packet */
    private static final int BATCH_SIZE = 500;

    /** 展开后行数上限，防止把学期全部周次铺满导致写入风暴 */
    private static final int MAX_ROWS = 8000;

    private static final long SEED = 20261201L;

    private final ScheduleSolver solver = new ScheduleSolver();

    private final ClazzMapper clazzMapper;
    private final ProgramCourseMapper programCourseMapper;
    private final TermMapper termMapper;
    private final CourseScheduleMapper scheduleMapper;
    private final CourseMapper courseMapper;
    private final com.huixuetong.mapper.RoomMapper roomMapper;

    // ==================== 体检 ====================

    @Override
    public SchedulePrecheck check(AutoPlanRequest request) {
        Assembly assembly = assemble(request);
        SchedulePrecheck precheck = solver.check(assembly.plan());
        String warning = assembly.warnings().isEmpty() ? null : String.join("；", assembly.warnings());
        String workload = workloadSummary(assembly.plan());
        return precheck.withMessage(join(join(warning, workload), auditSummary(auditLoad(assembly))));
    }

    // ==================== 试排 ====================

    @Override
    public Map<String, Object> preview(AutoPlanRequest request) {
        Assembly assembly = assemble(request);
        SchedulePlan plan = assembly.plan();
        SchedulePrecheck precheck = solver.check(plan);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("precheck", precheck);
        out.put("classStats", classStats(assembly));
        out.put("warnings", assembly.warnings());
        out.put("teacherWorkloads", teacherWorkloads(assembly.plan()));
        out.put("workloadLimit", WORKLOAD_LIMIT);
        if (!precheck.ok()) {
            out.put("ok", false);
            out.put("message", precheck.message());
            out.put("assignments", List.of());
            return out;
        }
        ScheduleResult result = solver.solve(plan);
        out.put("ok", result.feasible());
        out.put("message", result.message());
        out.put("metrics", result.metrics());
        out.put("conflicts", ScheduleSolver.validate(result.assignments()));
        out.put("assignments", toGrid(result.assignments(), plan, assembly.inferred()));
        out.put("loadAudit", auditLoad(assembly));
        HxtTerm term = resolveTerm(request);
        int[] weekRange = resolveWeekRange(request);
        out.put("weekFrom", weekRange[0]);
        out.put("weekTo", weekRange[1]);
        out.put("term", term);
        return out;
    }

    // ==================== 落库 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> apply(AutoPlanRequest request) {
        Assembly assembly = assemble(request);
        SchedulePlan plan = assembly.plan();
        SchedulePrecheck precheck = solver.check(plan);
        if (!precheck.ok()) {
            throw new IllegalArgumentException(precheck.message());
        }
        ScheduleResult result = solver.solve(plan);
        if (!result.feasible()) {
            throw new IllegalArgumentException(result.message());
        }
        List<String> conflicts = ScheduleSolver.validate(result.assignments());
        if (!conflicts.isEmpty()) {
            throw new IllegalStateException("排课结果存在冲突，已拒绝写入：" + conflicts.get(0));
        }

        HxtTerm term = resolveTerm(request);
        if (term == null) {
            throw new IllegalArgumentException("未找到目标学期，请先在学期管理中维护");
        }
        List<Integer> clazzIds = assembly.classes().stream().map(Clazz::getId).toList();

        // 1. 先清空该学期这些班的旧排课（重排语义）
        int removed = scheduleMapper.deleteByTermAndClazzIds(term.getId(), clazzIds);

        // 2. 按周次展开为具体日期
        int weekFrom = request.getWeekFrom() == null ? 1 : request.getWeekFrom();
        int weeks = term.getWeeks() == null ? 18 : term.getWeeks();
        int weekTo = request.getWeekTo() == null ? weeks : request.getWeekTo();
        if (weekFrom < 1 || weekTo > weeks || weekFrom > weekTo) {
            throw new IllegalArgumentException("周次范围不合法：学期共 " + weeks + " 周");
        }

        Map<String, SlotInference.Result> inferred = assembly.inferred();
        // 周次锚点必须是「学期第一周的周一」：学期的 begin_date 可能录成周中任意一天，
        // 直接用它加 day 会把整张课表整体错位（周一课落到周二、周五课落到周六）
        LocalDate termMonday = term.getBeginDate()
                .minusDays(term.getBeginDate().getDayOfWeek().getValue() - 1L);
        List<CourseSchedule> rows = new ArrayList<>();
        for (ScheduleResult.Assignment a : result.assignments()) {
            String roomName = roomNameOf(plan, a.roomId());
            // 连堂一次占多个大节：每个大节都必须单独落一行，否则长课会被少写一半
            int span = Math.max(a.lengthSlots(), 1);
            for (int k = 0; k < span; k++) {
                int slotOfDay = a.slotOfDay() + k;
                if (slotOfDay < 0 || slotOfDay >= SLOT_TIMES.length) {
                    break;
                }
                LocalTime start = SLOT_TIMES[slotOfDay][0];
                LocalTime end = SLOT_TIMES[slotOfDay][1];
                SlotInference.Result coursePlan = inferred.get(a.clazzId() + ":" + a.courseId());
                int firstWeek = weekFrom;
                int lastWeek = weekTo;
                if (coursePlan != null) {
                    // 课程自己的连续区间与本次请求的周次范围取交集
                    firstWeek = Math.max(firstWeek, coursePlan.weekFrom());
                    lastWeek = Math.min(lastWeek, coursePlan.weekTo());
                }
                for (int w = firstWeek; w <= lastWeek; w++) {
                    // 周次区间由课程推断结果决定；单/双周由这条任务的掩码决定
                    // （同一门课会被拆成单周、双周两条任务，不能只按课程判断奇偶）
                    if (!a.coversWeek(w)) {
                        continue;
                    }
                    LocalDate date = termMonday.plusWeeks(w - 1L).plusDays(a.day());
                    CourseSchedule row = new CourseSchedule();
                    row.setClazzId(a.clazzId());
                    row.setCourseId(a.courseId());
                    row.setTeacherId(a.teacherId());
                    row.setTermId(term.getId());
                    row.setClassDate(date);
                    row.setStartTime(start);
                    row.setEndTime(end);
                    row.setRoom(roomName);
                    row.setRoomId(a.roomId());
                    rows.add(row);
                }
            }
        }
        if (rows.size() > MAX_ROWS) {
            throw new IllegalArgumentException("本次将写入 " + rows.size() + " 条排课，超过上限 "
                    + MAX_ROWS + "，请缩小班级范围或减少周次");
        }

        // 3. 分批写入
        int inserted = 0;
        for (int i = 0; i < rows.size(); i += BATCH_SIZE) {
            List<CourseSchedule> chunk = rows.subList(i, Math.min(i + BATCH_SIZE, rows.size()));
            inserted += scheduleMapper.batchInsert(chunk);
        }

        log.info("一键排课落库: term={}, classes={}, 排课会话={}, 写入行数={}, 清除旧排课={}",
                term.getName(), clazzIds.size(), result.assignments().size(), inserted, removed);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("term", term);
        out.put("sessions", result.assignments().size());
        out.put("inserted", inserted);
        out.put("removed", removed);
        out.put("weekFrom", weekFrom);
        out.put("weekTo", weekTo);
        out.put("message", "已写入 " + inserted + " 条排课（" + weekFrom + "-" + weekTo + " 周），清除旧排课 " + removed + " 条");
        return out;
    }

    // ==================== 组装 SchedulePlan ====================

    /**
     * 课时核对：把「每周大节 × 2 小节 × 周数」折算的实排学时，与培养方案里填的学时对齐。
     * <p>
     * 排课器本身只认「每周几次」，每次占几个大节；它保证次数精确（不会多排也不会少排），
     * 但「学时是否对得上」取决于输入：单双周大节、数学周数与 hours 是分别填写的列。
     * 这里把差额算出来，供页面提示与对账。
     */
    /**
     * 课时核对：把「按学时推断出的周数与单双周大节」折算的实排学时，与方案学时对齐。
     * 推断本身就是为了让两者相等，这里只负责把「凑不整」的差额暴露出来。
     */
    private List<Map<String, Object>> auditLoad(Assembly assembly) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Clazz c : assembly.classes()) {
            for (SchedulePlan.PlanItem it : assembly.plan().items()) {
                if (!c.getId().equals(it.clazzId())) {
                    continue;
                }
                SlotInference.Result plan = assembly.inferred().get(c.getId() + ":" + it.courseId());
                if (plan == null) {
                    continue;
                }
                String declaredKey = c.getId() + ":" + it.courseId();
                if (rows.stream().anyMatch(r -> declaredKey.equals(r.get("key")))) {
                    continue;
                }
                Integer declared = assembly.declaredHours().get(declaredKey);
                int planned = plan.plannedHours();
                boolean ok = declared == null || declared <= 0 || planned == declared;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("key", declaredKey);
                row.put("clazzId", c.getId());
                row.put("clazzName", c.getName());
                row.put("courseId", it.courseId());
                row.put("courseName", it.courseName());
                row.put("weekFrom", plan.weekFrom());
                row.put("weekTo", plan.weekTo());
                row.put("slotsOdd", plan.slotsOdd());
                row.put("slotsEven", plan.slotsEven());
                row.put("teachWeeks", plan.teachWeeks());
                row.put("weekLabel", plan.label());
                row.put("plannedHours", planned);
                row.put("declaredHours", declared);
                row.put("diff", declared == null ? 0 : planned - declared);
                row.put("ok", ok);
                rows.add(row);
            }
        }
        return rows;
    }

    /** 课时核对结论，全部一致时返回 null（不污染体检文案） */
    private String auditSummary(List<Map<String, Object>> audit) {
        List<Map<String, Object>> bad = new ArrayList<>();
        for (Map<String, Object> row : audit) {
            if (!Boolean.TRUE.equals(row.get("ok"))) {
                bad.add(row);
            }
        }
        if (bad.isEmpty()) {
            return null;
        }
        Map<String, Object> first = bad.get(0);
        return "课时核对：" + bad.size() + " 门课的「每周大节 × 2 × 周数」与方案学时不一致（如 "
                + first.get("courseName") + " 实排 " + first.get("plannedHours") + " 学时 / 方案 "
                + first.get("declaredHours") + " 学时，差 " + first.get("diff")
                + "），请调整每周大节、学时或周次范围";
    }

    private int[] resolveWeekRange(AutoPlanRequest request) {
        HxtTerm term = resolveTerm(request);
        int weeks = term == null || term.getWeeks() == null ? 18 : term.getWeeks();
        int from = request.getWeekFrom() == null ? 1 : request.getWeekFrom();
        int to = request.getWeekTo() == null ? weeks : request.getWeekTo();
        if (from < 1) {
            from = 1;
        }
        if (to > weeks) {
            to = weeks;
        }
        if (from > to) {
            from = 1;
            to = weeks;
        }
        return new int[]{from, to};
    }

    /**
     * 装配排课输入。
     * <p>
     * 班级范围：请求里给了 clazzIds 就只排这些班（用于局部重排）；没给就是本学期全部班级。
     * 个别班级缺方案或缺当前学期课程时不阻断整批，只收集为 warnings 回显。
     */
    private Assembly assemble(AutoPlanRequest request) {
        List<HxtRoom> roomPool = resolveRooms(request);
        int days = request.getDaysPerWeek() == null ? 5 : request.getDaysPerWeek();
        int spd = request.getSlotsPerDay() == null ? 4 : request.getSlotsPerDay();

        List<Clazz> resolved = resolveClasses(request);
        if (resolved.isEmpty()) {
            throw new IllegalArgumentException("没有可排课的班级：请先在班级管理中新增班级并绑定培养方案");
        }

        Map<Integer, SchedulePlan.TimePreference> prefByCourse = new HashMap<>();
        if (request.getCourseRules() != null) {
            for (AutoPlanRequest.CourseRule rule : request.getCourseRules()) {
                if (rule.getCourseId() != null && rule.getTimePreference() != null) {
                    prefByCourse.put(rule.getCourseId(), parsePref(rule.getTimePreference()));
                }
            }
        }

        HxtTerm term = resolveTerm(request);
        int termWeeks = term != null && term.getWeeks() != null ? term.getWeeks() : 18;

        List<SchedulePlan.ClassInfo> classes = new ArrayList<>();
        List<SchedulePlan.PlanItem> items = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Map<String, SlotInference.Result> inferred = new LinkedHashMap<>();
        Map<String, Integer> declaredHours = new HashMap<>();
        boolean fromProgram = !Boolean.FALSE.equals(request.getFromProgram());

        if (!fromProgram && request.getItems() != null) {
            Map<Integer, Clazz> byId = new HashMap<>();
            for (Clazz c : resolved) {
                byId.put(c.getId(), c);
            }
            for (AutoPlanRequest.PlanItem it : request.getItems()) {
                Clazz c = byId.get(it.getClazzId());
                if (c != null && !classes.contains(c)) {
                    classes.add(new SchedulePlan.ClassInfo(c.getId(), c.getName(), 40));
                }
                items.add(new SchedulePlan.PlanItem(it.getClazzId(), it.getCourseId(), it.getCourseName(),
                        it.getTeacherId(), null,
                        it.getWeeklySessions() == null ? 1 : it.getWeeklySessions(),
                        it.getLengthSlots() == null ? 1 : it.getLengthSlots(),
                        prefByCourse.getOrDefault(it.getCourseId(), parsePref(it.getTimePreference()))));
            }
        } else {
            for (Clazz c : resolved) {
                if (c.getProgramId() == null) {
                    warnings.add("班级「" + c.getName() + "」未绑定培养方案，已跳过");
                    continue;
                }
                int termNo = c.getCurrentTermNo() == null ? 1 : c.getCurrentTermNo();
                List<HxtProgramCourse> courses = programCourseMapper.findRequiredByTerm(c.getProgramId(), termNo);
                if (courses.isEmpty()) {
                    warnings.add("班级「" + c.getName() + "」方案第 " + termNo + " 学期没有必修课，已跳过");
                    continue;
                }
                classes.add(new SchedulePlan.ClassInfo(c.getId(), c.getName(), 40));
                for (HxtProgramCourse pc : courses) {
                    SchedulePlan.TimePreference pref =
                            prefByCourse.getOrDefault(pc.getCourseId(), SchedulePlan.TimePreference.ANY);
                    // 学时是唯一输入：周数、单周/双周大节、起始周都由这里推断
                    String key = c.getId() + ":" + pc.getCourseId();
                    SlotInference.Result inf = SlotInference.of(pc.getHours(), termWeeks,
                            (long) c.getId() * 100003L + pc.getCourseId());
                    inferred.put(key, inf);
                    declaredHours.put(key, pc.getHours() == null ? 0 : pc.getHours());
                    int odd = inf.slotsOdd();
                    int even = inf.slotsEven();
                    // 两个数相等 = 每周都上，用一条全周任务表达；否则拆成单周 / 双周两条
                    if (odd == even && odd > 0) {
                        items.add(new SchedulePlan.PlanItem(c.getId(), pc.getCourseId(), pc.getCourseName(),
                                pc.getTeacherId(), pc.getTeacherName(), odd, 1, pref,
                                SchedulePlan.WeekParity.ALL));
                    } else {
                        if (odd > 0) {
                            items.add(new SchedulePlan.PlanItem(c.getId(), pc.getCourseId(), pc.getCourseName(),
                                    pc.getTeacherId(), pc.getTeacherName(), odd, 1, pref,
                                    SchedulePlan.WeekParity.ODD));
                        }
                        if (even > 0) {
                            items.add(new SchedulePlan.PlanItem(c.getId(), pc.getCourseId(), pc.getCourseName(),
                                    pc.getTeacherId(), pc.getTeacherName(), even, 1, pref,
                                    SchedulePlan.WeekParity.EVEN));
                        }
                    }
                }
            }
            if (classes.isEmpty()) {
                throw new IllegalArgumentException("没有可排课的班级：" + String.join("；", warnings));
            }
            long noTeacher = items.stream().filter(it -> it.teacherId() == null).count();
            if (noTeacher > 0) {
                warnings.add("有 " + noTeacher + " 门课未指定任课教师，本次排课不校验教师冲突（建议在课程管理里设置负责人）");
            }
        }

        List<SchedulePlan.Room> rooms = new ArrayList<>();
        for (HxtRoom room : roomPool) {
            rooms.add(new SchedulePlan.Room(room.getId(), room.getCode(),
                    room.getCapacity() == null ? 60 : room.getCapacity()));
        }

        List<SchedulePlan.SlotBan> bans = new ArrayList<>();
        if (request.getBans() != null) {
            for (AutoPlanRequest.Ban ban : request.getBans()) {
                if (ban.getDay() == null) {
                    continue;
                }
                bans.add(new SchedulePlan.SlotBan(ban.getDay(), parseHalf(ban.getHalf())));
            }
        }

        double maxOccupancy = request.getMaxOccupancy() == null
                ? SchedulePlan.DEFAULT_MAX_OCCUPANCY : request.getMaxOccupancy();

        SchedulePlan plan = new SchedulePlan(classes, items, rooms, days, spd, SEED, bans, maxOccupancy,
                SchedulePlan.Rules.defaults());
        List<Clazz> effective = new ArrayList<>();
        for (Clazz c : resolved) {
            if (classes.stream().anyMatch(ci -> ci.clazzId().equals(c.getId()))) {
                effective.add(c);
            }
        }
        return new Assembly(plan, effective, warnings, inferred, declaredHours);
    }

    /**
     * 教室池：优先用请求里选的教室；只给数量时按编号取前 N 间；都没给则全部可用教室。
     */
    private List<HxtRoom> resolveRooms(AutoPlanRequest request) {
        List<HxtRoom> all = roomMapper.list(null, null, 1);
        if (all == null) {
            all = List.of();
        }
        if (request.getRoomIds() != null && !request.getRoomIds().isEmpty()) {
            Map<Integer, HxtRoom> byId = new HashMap<>();
            for (HxtRoom r : all) {
                byId.put(r.getId(), r);
            }
            List<HxtRoom> picked = new ArrayList<>();
            for (Integer id : request.getRoomIds()) {
                HxtRoom r = byId.get(id);
                if (r == null) {
                    throw new IllegalArgumentException("教室不存在或已停用：id=" + id);
                }
                picked.add(r);
            }
            return picked;
        }
        if (request.getRoomCount() != null && request.getRoomCount() > 0) {
            return all.stream().limit(request.getRoomCount()).toList();
        }
        if (all.isEmpty()) {
            throw new IllegalArgumentException("还没有可用教室：请先在「教室管理」里维护教室");
        }
        return all;
    }

    /** 班级范围：显式给了就按给的，没给就是全部班级（整学期一起排） */
    private List<Clazz> resolveClasses(AutoPlanRequest request) {
        if (request.getClazzIds() != null && !request.getClazzIds().isEmpty()) {
            List<Clazz> list = new ArrayList<>();
            for (Integer id : request.getClazzIds()) {
                Clazz c = clazzMapper.getById(id);
                if (c == null) {
                    throw new IllegalArgumentException("班级不存在：id=" + id);
                }
                list.add(c);
            }
            return list;
        }
        List<Clazz> all = clazzMapper.listAll();
        return all == null ? List.of() : all;
    }

    /** 教师每周课时软上限：超过只提示，不阻断排课 */
    private static final int WORKLOAD_LIMIT = 12;

    /**
     * 按教师统计工作量：单周/双周分别累加，取较重的一周作为「周课时」。
     * 这是「教师资源是否够用」最直接的证据，也是教师课表的汇总口径。
     */
    private List<Map<String, Object>> teacherWorkloads(SchedulePlan plan) {
        Map<Integer, int[]> load = new LinkedHashMap<>();
        Map<Integer, Set<Integer>> courses = new LinkedHashMap<>();
        Map<Integer, Set<Integer>> classes = new LinkedHashMap<>();
        Map<Integer, String> names = new LinkedHashMap<>();
        for (SchedulePlan.PlanItem it : plan.items()) {
            if (it.teacherId() == null) {
                continue;
            }
            Integer tid = it.teacherId();
            int[] slot = load.computeIfAbsent(tid, k -> new int[2]);
            int mask = it.weekParity().mask();
            if ((mask & 1) != 0) {
                slot[0] += it.weeklySessions();
            }
            if ((mask & 2) != 0) {
                slot[1] += it.weeklySessions();
            }
            courses.computeIfAbsent(tid, k -> new LinkedHashSet<>()).add(it.courseId());
            classes.computeIfAbsent(tid, k -> new LinkedHashSet<>()).add(it.clazzId());
            if (it.teacherName() != null) {
                names.put(tid, it.teacherName());
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<Integer, int[]> e : load.entrySet()) {
            int weekly = Math.max(e.getValue()[0], e.getValue()[1]);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("teacherId", e.getKey());
            row.put("teacherName", names.getOrDefault(e.getKey(), "教师" + e.getKey()));
            row.put("courseCount", courses.getOrDefault(e.getKey(), Set.of()).size());
            row.put("clazzCount", classes.getOrDefault(e.getKey(), Set.of()).size());
            row.put("weeklySlots", weekly);
            row.put("weeklyHours", weekly * 2);
            row.put("over", weekly > WORKLOAD_LIMIT);
            rows.add(row);
        }
        rows.sort((a, b) -> Integer.compare((Integer) b.get("weeklySlots"), (Integer) a.get("weeklySlots")));
        return rows;
    }

    private String workloadSummary(SchedulePlan plan) {
        List<Map<String, Object>> rows = teacherWorkloads(plan);
        if (rows.isEmpty()) {
            return null;
        }
        int peak = (Integer) rows.get(0).get("weeklySlots");
        long over = rows.stream().filter(r -> Boolean.TRUE.equals(r.get("over"))).count();
        String base = "教师工作量：最高 " + peak + " 节/周（软上限 " + WORKLOAD_LIMIT + " 节）";
        return over > 0 ? base + "，" + over + " 位教师超限" : base;
    }

    /** 每个班的教学任务概览：课程数、每周次数、周学时 */
    private List<Map<String, Object>> classStats(Assembly assembly) {
        Map<Integer, List<SchedulePlan.PlanItem>> byClazz = new LinkedHashMap<>();
        for (SchedulePlan.PlanItem it : assembly.plan().items()) {
            byClazz.computeIfAbsent(it.clazzId(), k -> new ArrayList<>()).add(it);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Clazz c : assembly.classes()) {
            List<SchedulePlan.PlanItem> items = byClazz.getOrDefault(c.getId(), List.of());
            int courseCount = (int) items.stream().map(SchedulePlan.PlanItem::courseId).distinct().count();
            int sessions = items.stream().mapToInt(SchedulePlan.PlanItem::weeklySessions).sum();
            int slots = items.stream().mapToInt(it -> it.weeklySessions() * it.lengthSlots()).sum();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("clazzId", c.getId());
            row.put("clazzName", c.getName());
            row.put("programName", c.getProgramName());
            row.put("termNo", c.getCurrentTermNo());
            row.put("courseCount", courseCount);
            row.put("sessions", sessions);
            row.put("weeklySlots", slots);
            row.put("weeklyHours", slots * 2);
            rows.add(row);
        }
        return rows;
    }

    private static String join(String a, String b) {
        if (a == null || a.isEmpty()) {
            return b;
        }
        if (b == null || b.isEmpty()) {
            return a;
        }
        return a + "；" + b;
    }

    /** 装配结果：排课输入 + 实际参与的班级 + 跳过提示 */
    private record Assembly(SchedulePlan plan, List<Clazz> classes, List<String> warnings,
                            Map<String, SlotInference.Result> inferred,
                            Map<String, Integer> declaredHours) {
    }

    private HxtTerm resolveTerm(AutoPlanRequest request) {
        return request.getTermId() == null ? termMapper.findCurrent() : termMapper.getById(request.getTermId());
    }

    /**
     * 转成前端网格需要的平铺结构：一行一个课表格子。
     */
    private List<Map<String, Object>> toGrid(List<ScheduleResult.Assignment> assignments, SchedulePlan plan,
                                             Map<String, SlotInference.Result> inferred) {
        Map<String, String> teacherNameOf = new HashMap<>();
        for (SchedulePlan.PlanItem it : plan.items()) {
            if (it.teacherName() != null && !it.teacherName().isEmpty()) {
                teacherNameOf.putIfAbsent(it.clazzId() + ":" + it.courseId(), it.teacherName());
            }
        }
        List<Map<String, Object>> grid = new ArrayList<>();
        for (ScheduleResult.Assignment a : assignments) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("clazzId", a.clazzId());
            row.put("clazzName", a.clazzName());
            row.put("courseId", a.courseId());
            row.put("courseName", a.courseName());
            row.put("teacherId", a.teacherId());
            row.put("teacherName", teacherNameOf.get(a.clazzId() + ":" + a.courseId()));
            row.put("roomId", a.roomId());
            row.put("roomName", roomNameOf(plan, a.roomId()));
            row.put("day", a.day());
            row.put("slotOfDay", a.slotOfDay());
            row.put("slotIndex", a.slotIndex());
            row.put("lengthSlots", a.lengthSlots());
            row.put("weekParity", a.weekParity());
            row.put("weekParityLabel", a.weekParityLabel());
            SlotInference.Result inf = inferred.get(a.clazzId() + ":" + a.courseId());
            row.put("weekFrom", inf == null ? null : inf.weekFrom());
            row.put("weekTo", inf == null ? null : inf.weekTo());
            grid.add(row);
        }
        grid.sort(Comparator.comparing((Map<String, Object> m) -> (Integer) m.get("clazzId"))
                .thenComparing(m -> (Integer) m.get("slotIndex")));
        return grid;
    }

    private String roomNameOf(SchedulePlan plan, Integer roomId) {
        if (roomId == null) {
            return null;
        }
        return plan.rooms().stream()
                .filter(r -> r.roomId().equals(roomId))
                .map(SchedulePlan.Room::roomName)
                .findFirst()
                .orElse("教室" + roomId);
    }

    private static SchedulePlan.TimePreference parsePref(String value) {
        if (value == null) {
            return SchedulePlan.TimePreference.ANY;
        }
        return switch (value.toUpperCase()) {
            case "MORNING" -> SchedulePlan.TimePreference.MORNING;
            case "AFTERNOON" -> SchedulePlan.TimePreference.AFTERNOON;
            default -> SchedulePlan.TimePreference.ANY;
        };
    }

    private static SchedulePlan.SlotBan.Half parseHalf(String value) {
        if (value == null) {
            return SchedulePlan.SlotBan.Half.ALL;
        }
        return switch (value.toUpperCase()) {
            case "MORNING" -> SchedulePlan.SlotBan.Half.MORNING;
            case "AFTERNOON" -> SchedulePlan.SlotBan.Half.AFTERNOON;
            default -> SchedulePlan.SlotBan.Half.ALL;
        };
    }
}
