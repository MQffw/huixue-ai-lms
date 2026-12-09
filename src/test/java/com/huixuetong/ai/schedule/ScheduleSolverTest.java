package com.huixuetong.ai.schedule;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 一键排课求解器测试：覆盖率冲突、饱和度体检、禁排时段、课程时间要求、均匀度、连堂。
 */
@DisplayName("一键排课求解器")
class ScheduleSolverTest {

    private final ScheduleSolver solver = new ScheduleSolver();

    private static SchedulePlan.ClassInfo clazz(int id, int students) {
        return new SchedulePlan.ClassInfo(id, "班级" + id, students);
    }

    private static List<SchedulePlan.Room> rooms(int n) {
        List<SchedulePlan.Room> list = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            list.add(new SchedulePlan.Room(i, "教室" + i, 60));
        }
        return list;
    }

    private static List<SchedulePlan.PlanItem> planItems(int clazzId, int courseCount, int weekly, int teacherBase) {
        List<SchedulePlan.PlanItem> items = new ArrayList<>();
        for (int i = 1; i <= courseCount; i++) {
            items.add(SchedulePlan.PlanItem.of(clazzId, courseCount * 100 + i, "课程" + i, teacherBase + i, weekly));
        }
        return items;
    }

    @Test
    @DisplayName("常规场景：3 个班 × 4 门课 × 每周 2 次，零冲突")
    void normalCaseHasNoConflict() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40), clazz(2, 45), clazz(3, 50));
        List<SchedulePlan.PlanItem> items = new ArrayList<>();
        items.addAll(planItems(1, 4, 2, 100));
        items.addAll(planItems(2, 4, 2, 200));
        items.addAll(planItems(3, 4, 2, 300));

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(4)));

        assertTrue(r.feasible(), "应排出可行课表，实际：" + r.message());
        assertEquals(24, r.assignments().size());
        assertTrue(ScheduleSolver.validate(r.assignments()).isEmpty(),
                "存在冲突：" + ScheduleSolver.validate(r.assignments()));
        assertTrue(r.metrics().maxDaily() <= 4, "单班每日最多 4 门");
        assertTrue(r.metrics().minDaily() >= 1, "单班每日至少 1 门");
    }

    @Test
    @DisplayName("班级课时超过 20 格：直接判定不可行并说明原因")
    void classOverloadIsRejected() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40));
        List<SchedulePlan.PlanItem> items = planItems(1, 10, 3, 100);

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(5)));

        assertFalse(r.feasible());
        assertTrue(r.message().contains("超过 20 格"), "原因应说明超限，实际：" + r.message());
    }

    @Test
    @DisplayName("教室数量不足：总需求超过 20 格 × 教室数")
    void classroomCapacityIsChecked() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40), clazz(2, 40), clazz(3, 40));
        List<SchedulePlan.PlanItem> items = new ArrayList<>();
        items.addAll(planItems(1, 7, 1, 100));
        items.addAll(planItems(2, 7, 1, 200));
        items.addAll(planItems(3, 7, 1, 300));

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(1)));

        assertFalse(r.feasible());
        assertTrue(r.message().contains("教室容量不足"), "实际：" + r.message());
        assertTrue(r.message().contains("缺"), "应给出缺口格数，实际：" + r.message());
    }

    @Test
    @DisplayName("饱和度体检：教师课时顶格时拒绝开排，并给出需拆分的格数")
    void occupancyGateBlocksSaturatedTeacher() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40), clazz(2, 40));
        List<SchedulePlan.PlanItem> items = new ArrayList<>();
        // 一位教师 20 次课 = 满 20 格
        for (int i = 1; i <= 10; i++) {
            items.add(SchedulePlan.PlanItem.of(1, i, "课程" + i, 500, 2));
        }

        SchedulePrecheck check = solver.check(SchedulePlan.of(classes, items, rooms(10)));

        assertFalse(check.ok(), "教师饱和率 100% 应被拦截");
        assertEquals(1.0, check.teacherRate(), 0.001);
        assertTrue(check.message().contains("教师峰值课时"), "实际：" + check.message());
        assertTrue(check.message().contains("超过安全线"), "实际：" + check.message());
        assertFalse(solver.solve(SchedulePlan.of(classes, items, rooms(10))).feasible());
    }

    @Test
    @DisplayName("饱和度体检：教室占到 90% 以上时拒绝开排，并算出还差几间")
    void occupancyGateBlocksTightRooms() {
        List<SchedulePlan.ClassInfo> classes = new ArrayList<>();
        List<SchedulePlan.PlanItem> items = new ArrayList<>();
        for (int c = 1; c <= 10; c++) {
            classes.add(clazz(c, 40));
            items.addAll(planItems(c, 2, 9, c * 10));
        }

        SchedulePrecheck check = solver.check(SchedulePlan.of(classes, items, rooms(10)));

        assertFalse(check.ok(), "教室占用 90% 应被拦截，实际：" + check.message());
        assertTrue(check.message().contains("教室占用"), "实际：" + check.message());
        assertTrue(check.message().contains("还差"), "应给出缺口教室数，实际：" + check.message());
    }

    @Test
    @DisplayName("禁排时段：周五下午一条都不落")
    void blockedSlotIsRespected() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40));
        List<SchedulePlan.PlanItem> items = planItems(1, 6, 2, 100);
        List<SchedulePlan.SlotBan> bans = List.of(SchedulePlan.SlotBan.afternoon(4));

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(2), bans));

        assertTrue(r.feasible(), r.message());
        for (ScheduleResult.Assignment a : r.assignments()) {
            assertFalse(a.day() == 4 && a.slotOfDay() >= 2,
                    "周五下午被排了课：" + a.courseName() + " 第 " + a.slotOfDay() + " 节");
        }
        assertTrue(r.message().contains("禁排"), "结果应说明已避开禁排，实际：" + r.message());
    }

    @Test
    @DisplayName("课程时间要求：体育课只能排上午")
    void morningOnlyCourseStaysMorning() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40));
        List<SchedulePlan.PlanItem> items = new ArrayList<>();
        items.add(SchedulePlan.PlanItem.of(1, 1, "高等数学", 101, 2));
        items.add(SchedulePlan.PlanItem.at(1, 2, "体育", 102, 2, SchedulePlan.TimePreference.MORNING));

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(2)));

        assertTrue(r.feasible(), r.message());
        for (ScheduleResult.Assignment a : r.assignments()) {
            if ("体育".equals(a.courseName())) {
                assertTrue(a.slotOfDay() <= 1, "体育课被排到下午：" + a.slotOfDay());
            }
        }
    }

    @Test
    @DisplayName("规则互斥：体育要求上午，但上午全被禁排，应给出可执行提示")
    void conflictingRulesAreReported() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40));
        List<SchedulePlan.PlanItem> items = List.of(
                SchedulePlan.PlanItem.at(1, 2, "体育", 102, 2, SchedulePlan.TimePreference.MORNING));
        List<SchedulePlan.SlotBan> bans = new ArrayList<>();
        for (int d = 0; d < 5; d++) {
            bans.add(SchedulePlan.SlotBan.morning(d));
        }

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(2), bans));

        assertFalse(r.feasible());
        assertTrue(r.message().contains("约束互斥"), "实际：" + r.message());
    }

    @Test
    @DisplayName("同一教师教两个班：同格不得重复")
    void sameTeacherNeverOverlaps() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40), clazz(2, 40));
        List<SchedulePlan.PlanItem> items = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            items.add(SchedulePlan.PlanItem.of(1, i, "课程" + i, 999, 1));
            items.add(SchedulePlan.PlanItem.of(2, i + 50, "课程" + i, 999, 1));
        }

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(2)));

        assertTrue(r.feasible(), r.message());
        assertEquals(10, r.assignments().size());
        assertTrue(ScheduleSolver.validate(r.assignments()).isEmpty(),
                "教师跨班冲突：" + ScheduleSolver.validate(r.assignments()));
    }

    @Test
    @DisplayName("均匀分布：10 次课铺满 5 天，每天 2 门且方差接近 0")
    void sessionsSpreadEvenlyAcrossDays() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40));
        List<SchedulePlan.PlanItem> items = planItems(1, 10, 1, 100);

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(2)));

        assertTrue(r.feasible(), r.message());
        assertEquals(2, r.metrics().minDaily());
        assertEquals(2, r.metrics().maxDaily());
        assertTrue(r.metrics().dailyVariance() < 0.01, "方差应接近 0，实际：" + r.metrics().dailyVariance());
    }

    @Test
    @DisplayName("开关：同课不同天默认开启，同一门课不会两天压在一起")
    void distinctDaysOnByDefault() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40));
        List<SchedulePlan.PlanItem> items = List.of(
                SchedulePlan.PlanItem.of(1, 1, "高等数学", 101, 3));

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(2)));

        assertTrue(r.feasible(), r.message());
        long distinctDays = r.assignments().stream().mapToInt(ScheduleResult.Assignment::day).distinct().count();
        assertEquals(3, distinctDays, "默认应排到 3 个不同天");
    }

    @Test
    @DisplayName("开关：关掉均匀与同课不同天后，只剩硬约束，仍然零冲突")
    void rulesNoneStillHasNoConflict() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40), clazz(2, 45));
        List<SchedulePlan.PlanItem> items = new ArrayList<>();
        for (int c = 1; c <= 2; c++) {
            for (int i = 1; i <= 3; i++) {
                items.add(SchedulePlan.PlanItem.of(c, i, "课程" + i, 100 + i, 2));
            }
        }
        SchedulePlan plan = SchedulePlan.of(classes, items, rooms(3)).withRules(SchedulePlan.Rules.none());

        ScheduleResult r = solver.solve(plan);

        assertTrue(r.feasible(), r.message());
        assertEquals(12, r.assignments().size());
        assertTrue(ScheduleSolver.validate(r.assignments()).isEmpty(),
                "硬约束仍须满足：" + ScheduleSolver.validate(r.assignments()));
    }

    @Test
    @DisplayName("连堂：占两格且不跨天、不撞班级")
    void consecutiveSessionFitsInOneDay() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40));
        List<SchedulePlan.PlanItem> items = List.of(
                new SchedulePlan.PlanItem(1, 1, "实验课", 101, null, 2, 2,
                        SchedulePlan.TimePreference.ANY));

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(2)));

        assertTrue(r.feasible(), r.message());
        assertEquals(2, r.assignments().size());
        for (ScheduleResult.Assignment a : r.assignments()) {
            assertEquals(2, a.lengthSlots());
            assertTrue(a.slotOfDay() + a.lengthSlots() <= 4, "连堂跨天：" + a.slotOfDay());
        }
        assertTrue(ScheduleSolver.validate(r.assignments()).isEmpty());
    }

    @Test
    @DisplayName("课时不同的课程：每门课排出的次数严格等于每周次数，不多不少")
    void sessionCountIsExactPerCourse() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40), clazz(2, 42));
        List<SchedulePlan.PlanItem> items = List.of(
                SchedulePlan.PlanItem.of(1, 1, "高等数学", 101, 4),   // 周 4 次
                SchedulePlan.PlanItem.of(1, 2, "大学英语", 102, 2),   // 周 2 次
                SchedulePlan.PlanItem.of(1, 3, "体育", 103, 1),       // 周 1 次
                SchedulePlan.PlanItem.of(2, 1, "高等数学", 101, 4),
                SchedulePlan.PlanItem.of(2, 2, "大学英语", 102, 2),
                SchedulePlan.PlanItem.of(2, 3, "体育", 103, 1));

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(6)));

        assertTrue(r.feasible(), r.message());
        assertEquals(14, r.assignments().size(), "总次数必须等于各课每周次数之和（每班 4+2+1=7）");
        for (SchedulePlan.PlanItem it : items) {
            long n = r.assignments().stream()
                    .filter(a -> a.clazzId().equals(it.clazzId()) && a.courseId().equals(it.courseId()))
                    .count();
            assertEquals(it.weeklySessions(), n,
                    "班级 " + it.clazzId() + " 的「" + it.courseName() + "」次数不符");
        }
        assertTrue(ScheduleSolver.validate(r.assignments()).isEmpty());
    }

    @Test
    @DisplayName("课时不同：课时多的课不会被课时少的挤掉，每班总格数守恒")
    void totalSlotsMatchDemand() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40));
        List<SchedulePlan.PlanItem> items = List.of(
                SchedulePlan.PlanItem.of(1, 1, "高等数学", 101, 4),
                SchedulePlan.PlanItem.of(1, 2, "数据结构", 102, 3),
                SchedulePlan.PlanItem.of(1, 3, "体育", 103, 1));

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(3)));

        assertTrue(r.feasible(), r.message());
        int used = r.assignments().stream().mapToInt(ScheduleResult.Assignment::lengthSlots).sum();
        assertEquals(8, used, "1 个班一周应占 4+3+1=8 格");
        assertEquals(8, r.metrics().usedSlots());
    }

    @Test
    @DisplayName("单双周：单周课与双周课共用同一格，20 格装下 22 次课")
    void oddEvenShareSlot() {
        List<SchedulePlan.ClassInfo> classes = List.of(clazz(1, 40));
        List<SchedulePlan.PlanItem> items = List.of(
                new SchedulePlan.PlanItem(1, 1, "全周课A", 101, null, 5, 1,
                        SchedulePlan.TimePreference.ANY, SchedulePlan.WeekParity.ALL),
                new SchedulePlan.PlanItem(1, 2, "全周课B", 102, null, 5, 1,
                        SchedulePlan.TimePreference.ANY, SchedulePlan.WeekParity.ALL),
                new SchedulePlan.PlanItem(1, 3, "单周课A", 103, null, 5, 1,
                        SchedulePlan.TimePreference.ANY, SchedulePlan.WeekParity.ODD),
                new SchedulePlan.PlanItem(1, 4, "单周课B", 104, null, 1, 1,
                        SchedulePlan.TimePreference.ANY, SchedulePlan.WeekParity.ODD),
                new SchedulePlan.PlanItem(1, 5, "双周课A", 105, null, 5, 1,
                        SchedulePlan.TimePreference.ANY, SchedulePlan.WeekParity.EVEN),
                new SchedulePlan.PlanItem(1, 6, "双周课B", 106, null, 1, 1,
                        SchedulePlan.TimePreference.ANY, SchedulePlan.WeekParity.EVEN));

        ScheduleResult r = solver.solve(SchedulePlan.of(classes, items, rooms(1)));

        assertTrue(r.feasible(), r.message());
        assertEquals(22, r.assignments().size(), "22 次课必须全部排下");
        assertTrue(ScheduleSolver.validate(r.assignments()).isEmpty());
        // 单周 6 次 + 双周 6 次 + 全周 10 次，20 格必然出现「单周格与双周格重合」
        java.util.Map<Integer, Integer> maskBySlot = new java.util.HashMap<>();
        for (ScheduleResult.Assignment a : r.assignments()) {
            maskBySlot.merge(a.slotIndex(), a.weekParity(), (x, y) -> x | y);
        }
        assertTrue(maskBySlot.values().stream().anyMatch(m -> m == 3), "单周与双周应共用同一格");
    }

    @Test
    @DisplayName("单双周：同格单周+双周不算冲突，同层重复才算")
    void validateUnderstandsParity() {
        ScheduleResult.Assignment odd = new ScheduleResult.Assignment(
                1, "班1", 10, "单周课", 100, 1, 4, 1, 0, 1, 1);
        ScheduleResult.Assignment even = new ScheduleResult.Assignment(
                1, "班1", 11, "双周课", 101, 2, 4, 1, 0, 1, 2);
        ScheduleResult.Assignment odd2 = new ScheduleResult.Assignment(
                1, "班1", 12, "另一门单周课", 102, 3, 4, 1, 0, 1, 1);

        assertTrue(ScheduleSolver.validate(List.of(odd, even)).isEmpty(), "单周与双周共用同一格是合法的");
        assertFalse(ScheduleSolver.validate(List.of(odd, odd2)).isEmpty(), "两门单周课撞同一格应报冲突");
    }
}
