package com.huixuetong.ai.schedule;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 一键排课求解器（纯算法，无第三方依赖，可单测）。
 * <p>
 * 两步走：
 * <ol>
 *   <li>{@link #check} 饱和度体检：教师峰值、教室占用率均低于安全线（默认 90%）才允许开排；</li>
 *   <li>{@link #solve} 求解：预检 → 贪心（课时紧的先排）+ 随机重启 → 均匀度局部交换优化。</li>
 * </ol>
 * 约束分三层：
 * <ul>
 *   <li>硬约束：同班同格唯一、同教师同格唯一、同格并行 ≤ 教室数、连堂不跨天、禁排时段不落课、课程时间要求（上午/下午）</li>
 *   <li>软约束：单班每日课数均衡</li>
 *   <li>资源约束：饱和度超过安全线直接拒绝，而不是让算法空转</li>
 * </ul>
 * 单双周：时间网格分「单周层 / 双周层」，全周课占两层，单周课只占单周层、双周课只占双周层。
 * 因此单周课与双周课可以共用同一个格子（不同周上课），而同一层的两门课仍然互斥。
 * <p>
 * 实测边界：教室利用率 ≤ 95% 且教师课时未顶格时，上千次课都在毫秒级解出；
 * 100% 满格属结构性饱和，应当直接提示扩容。
 */
public class ScheduleSolver {

    /** 贪心失败后的随机重启上限 */
    private static final int MAX_RESTARTS = 40;

    /** 均匀度优化的最大轮次 */
    private static final int OPTIMIZE_ROUNDS = 400;

    /** 周层数：0=单周，1=双周 */
    private static final int LAYERS = 2;

    // ==================== 第一步：饱和度体检 ====================

    /**
     * 排课前的资源体检。ok=false 时不应调用 solve，message 可直接回显给管理员。
     */
    public SchedulePrecheck check(SchedulePlan plan) {
        String structural = structuralError(plan);
        if (structural != null) {
            return SchedulePrecheck.blocked(structural);
        }

        int slots = plan.slotCount();
        int roomCount = plan.rooms().size();
        Map<Integer, int[]> classLoad = new HashMap<>();
        Map<Integer, int[]> teacherLoad = new HashMap<>();
        int needOdd = 0;
        int needEven = 0;
        boolean hasParity = false;
        for (SchedulePlan.PlanItem it : plan.items()) {
            int per = it.weeklySessions() * it.lengthSlots();
            int mask = it.weekParity().mask();
            if (mask != SchedulePlan.WeekParity.ALL.mask()) {
                hasParity = true;
            }
            int[] cl = classLoad.computeIfAbsent(it.clazzId(), k -> new int[LAYERS]);
            for (int li = 0; li < LAYERS; li++) {
                if ((mask & (1 << li)) == 0) {
                    continue;
                }
                cl[li] += per;
                if (li == 0) {
                    needOdd += per;
                } else {
                    needEven += per;
                }
            }
            if (it.teacherId() != null) {
                int[] tl = teacherLoad.computeIfAbsent(it.teacherId(), k -> new int[LAYERS]);
                for (int li = 0; li < LAYERS; li++) {
                    if ((mask & (1 << li)) != 0) {
                        tl[li] += per;
                    }
                }
            }
        }
        int maxTeacherLoad = teacherLoad.values().stream().mapToInt(a -> Math.max(a[0], a[1])).max().orElse(0);
        int maxClassLoad = classLoad.values().stream().mapToInt(a -> Math.max(a[0], a[1])).max().orElse(0);
        // 单双周按「最重的那一周」计需求：单周课与双周课可以叠在同一格
        int totalNeed = Math.max(needOdd, needEven);
        int capacity = slots * roomCount;
        double threshold = plan.maxOccupancy();
        double teacherRate = maxTeacherLoad / (double) slots;
        double roomRate = totalNeed / (double) capacity;
        double classRate = maxClassLoad / (double) slots;

        List<String> issues = new ArrayList<>();
        if (totalNeed > capacity) {
            return SchedulePrecheck.blocked("教室容量不足：单周需 " + needOdd + " 格、双周需 " + needEven
                    + " 格，教室每格只能提供 " + capacity + " 格（" + slots + " 格 × " + roomCount
                    + " 间），缺 " + (totalNeed - capacity) + " 格，请增加教室或减少每周次数");
        }
        if (teacherRate >= threshold) {
            int safeLoad = (int) Math.floor(slots * threshold);
            int over = maxTeacherLoad - safeLoad;
            issues.add("教师峰值课时 " + maxTeacherLoad + "/" + slots + " 格（" + pct(teacherRate)
                    + "），超过安全线 " + pct(threshold) + "；需至少拆出 " + Math.max(over, 1)
                    + " 格给其他教师，或减少该教师的课程次数");
        }
        if (roomRate >= threshold) {
            int needRooms = (int) Math.ceil(totalNeed / (double) slots / threshold);
            issues.add("教室占用 " + totalNeed + "/" + capacity + " 格（" + pct(roomRate)
                    + "），超过安全线 " + pct(threshold) + "；按 " + slots + " 格 × " + needRooms
                    + " 间算才够留余量，当前 " + roomCount + " 间，还差 " + Math.max(needRooms - roomCount, 1) + " 间");
        }

        StringBuilder msg = new StringBuilder();
        if (issues.isEmpty()) {
            msg.append("资源校验通过：教师峰值 ").append(pct(teacherRate))
                    .append("（").append(maxTeacherLoad).append("/").append(slots).append(" 格）")
                    .append("，教室占用 ").append(pct(roomRate))
                    .append("，最满班级 ").append(pct(classRate))
                    .append("，可以排课");
            if (hasParity) {
                msg.append("（单双周按最重的一周计需求）");
            }
            if (plan.bans().size() > 0) {
                msg.append("；已应用 ").append(plan.bans().size()).append(" 条禁排规则");
            }
        } else {
            msg.append("不建议自动排课：").append(String.join("；", issues));
        }
        return new SchedulePrecheck(issues.isEmpty(), teacherRate, roomRate, classRate,
                maxTeacherLoad, maxClassLoad, totalNeed, capacity, roomCount, threshold, msg.toString());
    }

    // ==================== 第二步：求解 ====================

    public ScheduleResult solve(SchedulePlan plan) {
        SchedulePrecheck check = check(plan);
        if (!check.ok()) {
            return ScheduleResult.infeasible(check.message());
        }

        List<SchedulePlan.ClassInfo> classes = plan.classes();
        List<SchedulePlan.PlanItem> items = plan.items();
        int days = plan.daysPerWeek();
        int spd = plan.slotsPerDay();
        int slots = plan.slotCount();
        int roomCount = plan.rooms().size();

        String conflict = ruleConflictError(plan);
        if (conflict != null) {
            return ScheduleResult.infeasible(conflict);
        }

        Map<Integer, Integer> classIdx = new HashMap<>();
        for (int i = 0; i < classes.size(); i++) {
            classIdx.put(classes.get(i).clazzId(), i);
        }
        Map<Integer, Integer> teacherIdx = new HashMap<>();
        for (SchedulePlan.PlanItem it : items) {
            if (it.teacherId() != null && !teacherIdx.containsKey(it.teacherId())) {
                teacherIdx.put(it.teacherId(), teacherIdx.size());
            }
        }
        int classCount = classes.size();
        int teacherCount = Math.max(teacherIdx.size(), 1);

        // 1. 展开为「会话」：每周几次就是几个待排单元
        List<Session> sessions = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            SchedulePlan.PlanItem it = items.get(i);
            int ci = classIdx.get(it.clazzId());
            int ti = it.teacherId() == null ? -1 : teacherIdx.get(it.teacherId());
            int mask = it.weekParity().mask();
            for (int k = 0; k < it.weeklySessions(); k++) {
                sessions.add(new Session(i, ci, ti, it.lengthSlots(), it.timePreference(), mask));
            }
        }

        // 2. 统计课时负载，供排序使用
        int[] teacherLoad = new int[teacherCount];
        int[] classLoad = new int[classCount];
        for (Session s : sessions) {
            classLoad[s.ci]++;
            if (s.ti >= 0) {
                teacherLoad[s.ti]++;
            }
        }

        boolean[] blocked = new boolean[slots];
        for (int slot = 0; slot < slots; slot++) {
            blocked[slot] = plan.isBlocked(slot);
        }

        // 静态 MRV：可落时段的多少决定先后。「只能上午」「连堂」这类域很窄的必须最先排，
        // 否则会被别的课先把上午占满，导致窄域会话无解。
        for (Session s : sessions) {
            int count = 0;
            for (int slot = 0; slot < slots; slot++) {
                boolean okSlot = true;
                for (int k = 0; k < s.length; k++) {
                    int at = slot + k;
                    if (at >= slots || at % spd >= spd || blocked[at]
                            || !allowsTime(s.pref, at % spd, spd)) {
                        okSlot = false;
                        break;
                    }
                }
                if (okSlot) {
                    count++;
                }
            }
            s.domain = count;
        }
        sessions.sort((a, b) -> {
            int d = Integer.compare(a.domain, b.domain);
            if (d != 0) {
                return d;
            }
            int t = Integer.compare(loadOf(b, teacherLoad), loadOf(a, teacherLoad));
            if (t != 0) {
                return t;
            }
            int c = Integer.compare(classLoad[b.ci], classLoad[a.ci]);
            if (c != 0) {
                return c;
            }
            int l = Integer.compare(b.length, a.length);
            return l != 0 ? l : Integer.compare(a.item, b.item);
        });

        int[] assigned = new int[sessions.size()];
        int[] courseDayCount = new int[items.size() * days];

        // 3. 贪心 + 随机重启
        for (int attempt = 0; attempt < MAX_RESTARTS; attempt++) {
            Arrays.fill(assigned, -1);
            Arrays.fill(courseDayCount, 0);
            Ctx ctx = new Ctx(spd, slots, roomCount, blocked,
                    new int[classCount][slots], new int[teacherCount][slots],
                    new int[slots][LAYERS], new int[classCount][days], courseDayCount, assigned, plan.rules());
            Random rnd = new Random(plan.seed() + attempt * 7919L);

            boolean ok = true;
            for (int si = 0; si < sessions.size(); si++) {
                Session s = sessions.get(si);
                int bestSlot = -1;
                int bestScore = Integer.MAX_VALUE;
                for (int slot = 0; slot < slots; slot++) {
                    if (!ctx.fits(s, slot)) {
                        continue;
                    }
                    int score = ctx.score(s, slot, rnd);
                    if (score < bestScore) {
                        bestScore = score;
                        bestSlot = slot;
                    }
                }
                if (bestSlot < 0) {
                    ok = false;
                    break;
                }
                ctx.place(si, s, bestSlot);
            }
            if (!ok) {
                continue;
            }

            // 4. 均匀度优化（仅在要求均匀分布时执行）
            int moves = plan.rules().spreadEvenly() ? optimize(ctx, sessions, spd, classCount, days) : 0;

            return buildResult(plan, ctx, sessions, items, classes, moves, attempt);
        }

        return ScheduleResult.infeasible(diagnose(plan, sessions.size(), teacherLoad, slots, roomCount, blocked));
    }

    // ==================== 结构校验与冲突诊断 ====================

    /** 结构性问题：缺数据、超上限、引用不存在 */
    private String structuralError(SchedulePlan plan) {
        if (plan.classes().isEmpty()) {
            return "没有可排的班级";
        }
        if (plan.items().isEmpty()) {
            return "没有教学计划：请先指定每班要上哪些课、每周几次";
        }
        if (plan.rooms().isEmpty()) {
            return "未配置教室：请先维护可用教室数量";
        }
        int slots = plan.slotCount();
        Map<Integer, int[]> classLoad = new HashMap<>();
        for (SchedulePlan.ClassInfo c : plan.classes()) {
            classLoad.putIfAbsent(c.clazzId(), new int[LAYERS]);
        }
        Map<Integer, int[]> teacherLoad = new HashMap<>();
        for (SchedulePlan.PlanItem it : plan.items()) {
            if (!classLoad.containsKey(it.clazzId())) {
                return "教学计划引用了不存在的班级（clazzId=" + it.clazzId() + "）";
            }
            if (it.lengthSlots() > plan.slotsPerDay()) {
                return "课程「" + it.courseName() + "」连堂长度超过每日节次";
            }
            int need = it.weeklySessions() * it.lengthSlots();
            int mask = it.weekParity().mask();
            int[] cl = classLoad.get(it.clazzId());
            for (int li = 0; li < LAYERS; li++) {
                if ((mask & (1 << li)) != 0) {
                    cl[li] += need;
                }
            }
            if (it.teacherId() != null) {
                int[] tl = teacherLoad.computeIfAbsent(it.teacherId(), k -> new int[LAYERS]);
                for (int li = 0; li < LAYERS; li++) {
                    if ((mask & (1 << li)) != 0) {
                        tl[li] += need;
                    }
                }
            }
        }
        for (Map.Entry<Integer, int[]> e : classLoad.entrySet()) {
            int peak = Math.max(e.getValue()[0], e.getValue()[1]);
            if (peak > slots) {
                return "班级（id=" + e.getKey() + "）每周需占 " + peak + " 格，超过 " + slots + " 格上限";
            }
        }
        for (Map.Entry<Integer, int[]> e : teacherLoad.entrySet()) {
            int peak = Math.max(e.getValue()[0], e.getValue()[1]);
            if (peak > slots) {
                return "教师（id=" + e.getKey() + "）每周需上 " + peak + " 格，超过 " + slots + " 格上限";
            }
        }
        return null;
    }

    /** 规则互斥：课程要求上午，但所有上午都被禁排规则挡掉（反之亦然） */
    private String ruleConflictError(SchedulePlan plan) {
        int spd = plan.slotsPerDay();
        for (SchedulePlan.PlanItem it : plan.items()) {
            int usable = 0;
            for (int sod = 0; sod < spd; sod++) {
                if (!it.allows(sod, spd)) {
                    continue;
                }
                boolean anyDay = false;
                for (int d = 0; d < plan.daysPerWeek(); d++) {
                    if (!plan.isBlocked(plan.indexOf(d, sod))) {
                        anyDay = true;
                        break;
                    }
                }
                if (anyDay) {
                    usable++;
                }
            }
            if (usable == 0) {
                return "约束互斥：课程「" + it.courseName() + "」要求"
                        + switch (it.timePreference()) {
                    case MORNING -> "上午";
                    case AFTERNOON -> "下午";
                    default -> "任意时段";
                } + "，但该时段已被禁排规则全部占满，请调整禁排规则";
            }
        }
        return null;
    }

    /**
     * 求解失败时给出可执行的诊断，而不是笼统的「排不出来」。
     */
    private String diagnose(SchedulePlan plan, int sessionCount, int[] teacherLoad, int slots, int roomCount,
                            boolean[] blocked) {
        int maxTeacherLoad = 0;
        for (int load : teacherLoad) {
            maxTeacherLoad = Math.max(maxTeacherLoad, load);
        }
        double roomUsage = sessionCount / (double) (slots * roomCount);
        StringBuilder sb = new StringBuilder("未能在 " + MAX_RESTARTS + " 次随机重启内排出零冲突课表：");
        sb.append("共 ").append(sessionCount).append(" 次课，教室利用率 ").append(pct(roomUsage));
        int blockedCount = 0;
        for (boolean b : blocked) {
            if (b) {
                blockedCount++;
            }
        }
        if (blockedCount > 0) {
            sb.append("，禁排时段占用 ").append(blockedCount).append("/").append(slots).append(" 格");
        }
        if (maxTeacherLoad >= slots) {
            sb.append("；有教师每周课时达到 ").append(maxTeacherLoad)
                    .append(" 格（上限 ").append(slots).append("），已无任何空档，须拆分教学任务或增加任课教师");
        } else if (roomUsage >= 0.95) {
            sb.append("；教室已接近占满，缺少可腾挪的整班时段，建议增加教室或降低每周次数");
        } else {
            sb.append("；教师课时分布过于集中，或禁排与课程时间要求互相挤压，建议放宽「同课不同天」或调整禁排规则");
        }
        return sb.toString();
    }

    private static String pct(double rate) {
        return Math.round(rate * 100) + "%";
    }

    /** 时间要求判定：上午 = 前一半大节，下午 = 后一半 */
    private static boolean allowsTime(SchedulePlan.TimePreference pref, int slotOfDay, int slotsPerDay) {
        return switch (pref) {
            case ANY -> true;
            case MORNING -> slotOfDay < slotsPerDay / 2;
            case AFTERNOON -> slotOfDay >= slotsPerDay / 2;
        };
    }

    // ==================== 均匀度优化 ====================

    private int optimize(Ctx ctx, List<Session> sessions, int spd, int classCount, int days) {
        int moves = 0;
        for (int round = 0; round < OPTIMIZE_ROUNDS; round++) {
            boolean improved = false;
            for (int ci = 0; ci < classCount; ci++) {
                int dMax = 0;
                int dMin = 0;
                for (int d = 1; d < days; d++) {
                    if (ctx.clsDay[ci][d] > ctx.clsDay[ci][dMax]) {
                        dMax = d;
                    }
                    if (ctx.clsDay[ci][d] < ctx.clsDay[ci][dMin]) {
                        dMin = d;
                    }
                }
                if (ctx.clsDay[ci][dMax] - ctx.clsDay[ci][dMin] < 2) {
                    continue;
                }
                for (int si = 0; si < sessions.size() && !improved; si++) {
                    Session s = sessions.get(si);
                    int old = ctx.assigned[si];
                    if (s.ci != ci || old < 0 || old / spd != dMax) {
                        continue;
                    }
                    int target = -1;
                    if (ctx.fitsAfterUnplace(si, s, dMin * spd + old % spd)) {
                        target = dMin * spd + old % spd;
                    } else {
                        for (int sod = 0; sod < spd && target < 0; sod++) {
                            int slot = dMin * spd + sod;
                            if (ctx.fitsAfterUnplace(si, s, slot)) {
                                target = slot;
                            }
                        }
                    }
                    if (target < 0) {
                        continue;
                    }
                    ctx.unplace(si, s, old);
                    ctx.place(si, s, target);
                    moves++;
                    improved = true;
                }
            }
            if (!improved) {
                break;
            }
        }
        return moves;
    }

    // ==================== 结果组装 ====================

    private ScheduleResult buildResult(SchedulePlan plan, Ctx ctx, List<Session> sessions,
                                       List<SchedulePlan.PlanItem> items, List<SchedulePlan.ClassInfo> classes,
                                       int moves, int restarts) {
        int spd = plan.slotsPerDay();
        int slots = plan.slotCount();
        int roomCount = plan.rooms().size();

        List<SchedulePlan.Room> rooms = new ArrayList<>(plan.rooms());
        rooms.sort(Comparator.comparingInt(SchedulePlan.Room::capacity).reversed());

        // 教室分配：按班级人数从多到少，逐个找「同一时段的所有周层都空着」的教室；
        // 单周课与双周课可以拿到同一间教室（不同周上课）。
        boolean[][][] roomUsed = new boolean[slots][LAYERS][roomCount];
        Map<Integer, Integer> sessionRoom = new HashMap<>();
        Integer[] order = new Integer[sessions.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> {
            int sa = classes.get(sessions.get(a).ci).studentCount();
            int sb = classes.get(sessions.get(b).ci).studentCount();
            if (sa != sb) {
                return Integer.compare(sb, sa);
            }
            return Integer.compare(a, b);
        });
        for (int si : order) {
            Session s = sessions.get(si);
            int slot = ctx.assigned[si];
            if (slot < 0) {
                continue;
            }
            for (int r = 0; r < roomCount; r++) {
                if (!roomFree(roomUsed, s, slot, r, slots)) {
                    continue;
                }
                for (int k = 0; k < s.length && slot + k < slots; k++) {
                    for (int li = 0; li < LAYERS; li++) {
                        if ((s.mask & (1 << li)) != 0) {
                            roomUsed[slot + k][li][r] = true;
                        }
                    }
                }
                sessionRoom.put(si, rooms.get(r).roomId());
                break;
            }
        }

        List<ScheduleResult.Assignment> assignments = new ArrayList<>();
        int cellsOdd = 0;
        int cellsEven = 0;
        int parityCourses = 0;
        for (int si = 0; si < sessions.size(); si++) {
            Session s = sessions.get(si);
            int slot = ctx.assigned[si];
            if (slot < 0) {
                continue;
            }
            SchedulePlan.PlanItem it = items.get(s.item);
            SchedulePlan.ClassInfo ci = classes.get(s.ci);
            assignments.add(new ScheduleResult.Assignment(
                    ci.clazzId(), ci.clazzName(), it.courseId(), it.courseName(), it.teacherId(),
                    sessionRoom.get(si), slot, slot / spd, slot % spd, s.length, s.mask));
            if ((s.mask & 1) != 0) {
                cellsOdd += s.length;
            }
            if ((s.mask & 2) != 0) {
                cellsEven += s.length;
            }
        }
        for (SchedulePlan.PlanItem it : items) {
            if (it.weekParity() != SchedulePlan.WeekParity.ALL) {
                parityCourses++;
            }
        }
        assignments.sort(Comparator.comparingInt(ScheduleResult.Assignment::slotIndex)
                .thenComparing(ScheduleResult.Assignment::clazzId));

        int minDaily = Integer.MAX_VALUE;
        int maxDaily = 0;
        double varSum = 0;
        int classCount = classes.size();
        for (int ci = 0; ci < classCount; ci++) {
            int dayMax = 0;
            int dayMin = Integer.MAX_VALUE;
            double mean = 0;
            for (int d = 0; d < plan.daysPerWeek(); d++) {
                int c = ctx.clsDay[ci][d];
                dayMax = Math.max(dayMax, c);
                dayMin = Math.min(dayMin, c);
                mean += c;
            }
            mean /= plan.daysPerWeek();
            double var = 0;
            for (int d = 0; d < plan.daysPerWeek(); d++) {
                var += Math.pow(ctx.clsDay[ci][d] - mean, 2);
            }
            varSum += var / plan.daysPerWeek();
            minDaily = Math.min(minDaily, dayMin == Integer.MAX_VALUE ? 0 : dayMin);
            maxDaily = Math.max(maxDaily, dayMax);
        }
        // 利用率按「一周」计：单双周各自只算一层，取两层的平均占格
        int usedSlots = (cellsOdd + cellsEven) / LAYERS;
        double capacity = (double) slots * roomCount;
        ScheduleResult.Metrics metrics = new ScheduleResult.Metrics(
                sessions.size(), usedSlots, capacity == 0 ? 0 : usedSlots / capacity,
                minDaily == Integer.MAX_VALUE ? 0 : minDaily, maxDaily,
                classCount == 0 ? 0 : varSum / classCount, restarts);

        StringBuilder msg = new StringBuilder();
        msg.append("排课成功：").append(sessions.size()).append(" 次课覆盖 ").append(classCount).append(" 个班，")
                .append("教室利用率 ").append(pct(metrics.capacityUsage()))
                .append("，单班每日 ").append(metrics.minDaily()).append("~").append(metrics.maxDaily()).append(" 门")
                .append("，每日课数方差 ").append(String.format("%.2f", metrics.dailyVariance()));
        if (parityCourses > 0) {
            msg.append("，含 ").append(parityCourses).append(" 门单双周课程");
        }
        if (moves > 0) {
            msg.append("，均匀度优化 ").append(moves).append(" 次");
        }
        if (plan.bans().size() > 0) {
            msg.append("，已避开 ").append(plan.bans().size()).append(" 条禁排规则");
        }
        return new ScheduleResult(true, msg.toString(), assignments, metrics);
    }

    private static boolean roomFree(boolean[][][] used, Session s, int slot, int roomIdx, int slots) {
        for (int k = 0; k < s.length; k++) {
            int at = slot + k;
            if (at >= slots) {
                return false;
            }
            for (int li = 0; li < LAYERS; li++) {
                if ((s.mask & (1 << li)) != 0 && used[at][li][roomIdx]) {
                    return false;
                }
            }
        }
        return true;
    }

    private int loadOf(Session s, int[] teacherLoad) {
        return s.ti >= 0 ? teacherLoad[s.ti] : 0;
    }

    // ==================== 内部结构 ====================

    /** 一个待排单元（某班某课的一次课） */
    private static final class Session {
        final int item;
        final int ci;
        final int ti;
        final int length;
        final SchedulePlan.TimePreference pref;
        /** 周层掩码：3=全周 1=单周 2=双周 */
        final int mask;
        /** 可落时段数（静态 MRV 排序用） */
        int domain;

        Session(int item, int ci, int ti, int length, SchedulePlan.TimePreference pref, int mask) {
            this.item = item;
            this.ci = ci;
            this.ti = ti;
            this.length = length;
            this.pref = pref;
            this.mask = mask;
        }
    }

    /** 占用状态：班级/教师占用掩码、每格每层负载、每日课数、课程每日次数、禁排标记 */
    private static final class Ctx {
        final int spd;
        final int slots;
        final int roomCount;
        final boolean[] blocked;
        final int[][] clsBusy;
        final int[][] tchBusy;
        final int[][] slotLoad;
        final int[][] clsDay;
        final int[] courseDayCount;
        final int[] assigned;

        final boolean spreadEvenly;
        final boolean distinctDays;

        Ctx(int spd, int slots, int roomCount, boolean[] blocked,
            int[][] clsBusy, int[][] tchBusy, int[][] slotLoad, int[][] clsDay,
            int[] courseDayCount, int[] assigned, SchedulePlan.Rules rules) {
            this.spd = spd;
            this.slots = slots;
            this.roomCount = roomCount;
            this.blocked = blocked;
            this.clsBusy = clsBusy;
            this.tchBusy = tchBusy;
            this.slotLoad = slotLoad;
            this.clsDay = clsDay;
            this.courseDayCount = courseDayCount;
            this.assigned = assigned;
            this.spreadEvenly = rules.spreadEvenly();
            this.distinctDays = rules.distinctDaysPerCourse();
        }

        boolean fits(Session s, int slot) {
            if (slot % spd + s.length > spd) {
                return false;
            }
            for (int k = 0; k < s.length; k++) {
                if (!fitsAt(s, slot + k)) {
                    return false;
                }
            }
            return true;
        }

        private boolean fitsAt(Session s, int slot) {
            if (slot < 0 || slot >= slots) {
                return false;
            }
            if (blocked[slot]) {
                return false;
            }
            if (!allows(s.pref, slot % spd)) {
                return false;
            }
            int day = slot / spd;
            if (distinctDays && courseDayCount[s.item * (slots / spd) + day] > 0) {
                return false;
            }
            if ((clsBusy[s.ci][slot] & s.mask) != 0) {
                return false;
            }
            if (s.ti >= 0 && (tchBusy[s.ti][slot] & s.mask) != 0) {
                return false;
            }
            for (int li = 0; li < LAYERS; li++) {
                if ((s.mask & (1 << li)) != 0 && slotLoad[slot][li] >= roomCount) {
                    return false;
                }
            }
            return true;
        }

        private boolean allows(SchedulePlan.TimePreference pref, int slotOfDay) {
            return allowsTime(pref, slotOfDay, spd);
        }

        int score(Session s, int slot, Random rnd) {
            // 无均匀要求时完全随机落位，不夹带任何教学偏好
            int sc = spreadEvenly ? clsDay[s.ci][slot / spd] * 10 : 0;
            return sc + rnd.nextInt(6);
        }

        void place(int si, Session s, int slot) {
            int day = slot / spd;
            for (int k = 0; k < s.length; k++) {
                int at = slot + k;
                for (int li = 0; li < LAYERS; li++) {
                    if ((s.mask & (1 << li)) == 0) {
                        continue;
                    }
                    clsBusy[s.ci][at] |= (1 << li);
                    if (s.ti >= 0) {
                        tchBusy[s.ti][at] |= (1 << li);
                    }
                    slotLoad[at][li]++;
                }
            }
            clsDay[s.ci][day]++;
            courseDayCount[s.item * (slots / spd) + day]++;
            assigned[si] = slot;
        }

        void unplace(int si, Session s, int slot) {
            int day = slot / spd;
            for (int k = 0; k < s.length; k++) {
                int at = slot + k;
                for (int li = 0; li < LAYERS; li++) {
                    if ((s.mask & (1 << li)) == 0) {
                        continue;
                    }
                    clsBusy[s.ci][at] &= ~(1 << li);
                    if (s.ti >= 0) {
                        tchBusy[s.ti][at] &= ~(1 << li);
                    }
                    slotLoad[at][li]--;
                }
            }
            clsDay[s.ci][day]--;
            courseDayCount[s.item * (slots / spd) + day]--;
            assigned[si] = -1;
        }

        /** 供均匀度优化试探：假设把该会话从当前位置挪到 slot 后是否可行 */
        boolean fitsAfterUnplace(int si, Session s, int slot) {
            if (slot < 0 || slot + s.length > slots || slot % spd + s.length > spd) {
                return false;
            }
            int days = slots / spd;
            int day = slot / spd;
            int oldDay = assigned[si] / spd;
            int sameDay = courseDayCount[s.item * days + day] - (oldDay == day ? 1 : 0);
            if (distinctDays && sameDay > 0) {
                return false;
            }
            for (int k = 0; k < s.length; k++) {
                int at = slot + k;
                if (blocked[at] || !allows(s.pref, at % spd)) {
                    return false;
                }
                boolean self = coveredBySelf(si, s, at);
                if (!self && (clsBusy[s.ci][at] & s.mask) != 0) {
                    return false;
                }
                if (s.ti >= 0 && !self && (tchBusy[s.ti][at] & s.mask) != 0) {
                    return false;
                }
                for (int li = 0; li < LAYERS; li++) {
                    if ((s.mask & (1 << li)) == 0) {
                        continue;
                    }
                    int load = slotLoad[at][li] - (self ? 1 : 0);
                    if (load >= roomCount) {
                        return false;
                    }
                }
            }
            return true;
        }

        private boolean coveredBySelf(int si, Session s, int at) {
            int old = assigned[si];
            return old >= 0 && at >= old && at < old + s.length;
        }
    }

    // ==================== 结果校验（入库前兜底） ====================

    /**
     * 校验排课结果是否满足硬约束，返回冲突描述；空表示零冲突。
     * 入库前再跑一次，作为「算法有 bug 也不会写脏数据」的兜底。
     * 单双周按层校验：单周课与双周课共用同一格不算冲突。
     */
    public static List<String> validate(List<ScheduleResult.Assignment> assignments) {
        List<String> errors = new ArrayList<>();
        Map<String, Integer> seen = new HashMap<>();
        for (ScheduleResult.Assignment a : assignments) {
            int mask = a.weekParity() == 0 ? SchedulePlan.WeekParity.ALL.mask() : a.weekParity();
            for (int k = 0; k < a.lengthSlots(); k++) {
                int slot = a.slotIndex() + k;
                errors.addAll(checkCell(seen, "C" + a.clazzId() + "#" + slot, mask,
                        "班级冲突：" + a.clazzName() + " 第 " + slot + " 格被重复排课"));
                if (a.teacherId() != null) {
                    errors.addAll(checkCell(seen, "T" + a.teacherId() + "#" + slot, mask,
                            "教师冲突：教师 " + a.teacherId() + " 第 " + slot + " 格被重复排课"));
                }
                if (a.roomId() != null) {
                    errors.addAll(checkCell(seen, "R" + a.roomId() + "#" + slot, mask,
                            "教室冲突：教室 " + a.roomId() + " 第 " + slot + " 格被重复占用"));
                }
            }
        }
        return errors;
    }

    private static List<String> checkCell(Map<String, Integer> seen, String key, int mask, String message) {
        Integer old = seen.get(key);
        if (old == null) {
            seen.put(key, mask);
            return List.of();
        }
        if ((old & mask) == 0) {
            // 单双周互不重叠：合并层位后继续
            seen.put(key, old | mask);
            return List.of();
        }
        return List.of(message);
    }
}
