package com.huixuetong.ai.schedule;

import java.util.List;

/**
 * 一键排课输入：教学计划 + 教室资源 + 时间网格 + 排课约束。
 * <p>
 * 时间网格默认 5 天 × 4 大节 = 20 格（每个大节按 2 小节计）；
 * 教室数量决定同一格最多能并行几个班上课。
 * <p>
 * 输入纯结构化，不依赖数据库；由调用方从 clazz / course / course_schedule 组装。
 */
public record SchedulePlan(
        List<ClassInfo> classes,
        List<PlanItem> items,
        List<Room> rooms,
        int daysPerWeek,
        int slotsPerDay,
        long seed,
        List<SlotBan> bans,
        double maxOccupancy,
        Rules rules) {

    /** 默认安全线：教师或教室饱和率达到 90% 就不建议自动排课 */
    public static final double DEFAULT_MAX_OCCUPANCY = 0.9;

    public SchedulePlan {
        classes = classes == null ? List.of() : List.copyOf(classes);
        items = items == null ? List.of() : List.copyOf(items);
        rooms = rooms == null ? List.of() : List.copyOf(rooms);
        bans = bans == null ? List.of() : List.copyOf(bans);
        if (daysPerWeek <= 0) {
            daysPerWeek = 5;
        }
        if (slotsPerDay <= 0) {
            slotsPerDay = 4;
        }
        if (maxOccupancy <= 0 || maxOccupancy > 1) {
            maxOccupancy = DEFAULT_MAX_OCCUPANCY;
        }
        if (rules == null) {
            rules = Rules.defaults();
        }
    }

    /** 默认 5 天 × 4 节 = 20 格，无额外禁排约束，安全线 90% */
    public static SchedulePlan of(List<ClassInfo> classes, List<PlanItem> items, List<Room> rooms) {
        return new SchedulePlan(classes, items, rooms, 5, 4, 20261201L, List.of(),
                DEFAULT_MAX_OCCUPANCY, Rules.defaults());
    }

    /** 复制一份并替换可开关规则（如只保留硬约束时传 {@link Rules#none()}） */
    public SchedulePlan withRules(Rules newRules) {
        return new SchedulePlan(classes, items, rooms, daysPerWeek, slotsPerDay, seed, bans, maxOccupancy, newRules);
    }

    /** 带禁排约束的构造（如「周五下午不排课」） */
    public static SchedulePlan of(List<ClassInfo> classes, List<PlanItem> items, List<Room> rooms,
                                  List<SlotBan> bans) {
        return new SchedulePlan(classes, items, rooms, 5, 4, 20261201L, bans,
                DEFAULT_MAX_OCCUPANCY, Rules.defaults());
    }

    public int slotCount() {
        return daysPerWeek * slotsPerDay;
    }

    public int dayOf(int slotIndex) {
        return slotIndex / slotsPerDay;
    }

    public int slotOfDay(int slotIndex) {
        return slotIndex % slotsPerDay;
    }

    public int indexOf(int day, int slotOfDay) {
        return day * slotsPerDay + slotOfDay;
    }

    /** 该格是否被禁排规则挡住（如周五下午） */
    public boolean isBlocked(int slotIndex) {
        int day = dayOf(slotIndex);
        int sod = slotOfDay(slotIndex);
        for (SlotBan ban : bans) {
            if (ban.hits(day, sod, slotsPerDay)) {
                return true;
            }
        }
        return false;
    }

    /** 时段禁排规则：某天的全天 / 上午 / 下午不可排课 */
    public record SlotBan(int day, Half half) {

        public enum Half {
            /** 全天 */
            ALL,
            /** 上午（前一半大节） */
            MORNING,
            /** 下午（后一半大节） */
            AFTERNOON
        }

        public static SlotBan wholeDay(int day) {
            return new SlotBan(day, Half.ALL);
        }

        public static SlotBan morning(int day) {
            return new SlotBan(day, Half.MORNING);
        }

        public static SlotBan afternoon(int day) {
            return new SlotBan(day, Half.AFTERNOON);
        }

        boolean hits(int targetDay, int slotOfDay, int slotsPerDay) {
            if (targetDay != day) {
                return false;
            }
            int mid = slotsPerDay / 2;
            return switch (half) {
                case ALL -> true;
                case MORNING -> slotOfDay < mid;
                case AFTERNOON -> slotOfDay >= mid;
            };
        }
    }

    /** 课程的时间偏好：不限 / 只能上午 / 只能下午 */
    public enum TimePreference {
        ANY,
        MORNING,
        AFTERNOON
    }

    /**
     * 周次类型：全周 / 单周 / 双周。
     * <p>
     * 用两个「周层」表示：第 0 层 = 单周，第 1 层 = 双周，mask 为占用的层位。
     * 全周课占两层，单双周各占一层，因此单周课与双周课可以共用同一个格子（不同周上），
     * 而同一层的两门课仍然互斥。
     */
    public enum WeekParity {
        /** 每周都上 */
        ALL(3),
        /** 仅单周（第 1、3、5… 周） */
        ODD(1),
        /** 仅双周（第 2、4、6… 周） */
        EVEN(2);

        private final int mask;

        WeekParity(int mask) {
            this.mask = mask;
        }

        public int mask() {
            return mask;
        }

        /** 占几层（全周 2，单/双周 1），课时与容量都按层计算 */
        public int layers() {
            return Integer.bitCount(mask);
        }

        public String label() {
            return switch (this) {
                case ALL -> "全周";
                case ODD -> "单周";
                case EVEN -> "双周";
            };
        }

        /** 数据库存的 0/1/2 → 枚举；空或非法按全周处理 */
        public static WeekParity of(Integer code) {
            if (code == null) {
                return ALL;
            }
            return switch (code) {
                case 1 -> ODD;
                case 2 -> EVEN;
                default -> ALL;
            };
        }
    }

    /** 班级 */
    public record ClassInfo(Integer clazzId, String clazzName, int studentCount) {
    }

    /**
     * 教学计划项：某班某课每周上几次、由谁上、时间上有什么要求。
     *
     * @param weeklySessions 每周次数（1 次 = 占 1 个格）
     * @param lengthSlots    每次占几格（1=单节，2=连堂）
     * @param timePreference 时间要求：体育课要求上午即填 MORNING；不填表示不限
     * @param weekParity     周次类型：全周 / 单周 / 双周，默认全周
     */
    public record PlanItem(
            Integer clazzId,
            Integer courseId,
            String courseName,
            Integer teacherId,
            String teacherName,
            int weeklySessions,
            int lengthSlots,
            TimePreference timePreference,
            WeekParity weekParity) {

        /** 兼容旧调用：不传周次类型即全周 */
        public PlanItem(Integer clazzId, Integer courseId, String courseName, Integer teacherId,
                        String teacherName, int weeklySessions, int lengthSlots,
                        TimePreference timePreference) {
            this(clazzId, courseId, courseName, teacherId, teacherName, weeklySessions, lengthSlots,
                    timePreference, WeekParity.ALL);
        }

        public PlanItem {
            if (weeklySessions <= 0) {
                weeklySessions = 1;
            }
            if (lengthSlots <= 0) {
                lengthSlots = 1;
            }
            if (timePreference == null) {
                timePreference = TimePreference.ANY;
            }
            if (weekParity == null) {
                weekParity = WeekParity.ALL;
            }
        }

        /** 占用层数：全周 2 层，单/双周 1 层 */
        public int layers() {
            return weekParity.layers();
        }

        public static PlanItem of(Integer clazzId, Integer courseId, String courseName,
                                  Integer teacherId, int weeklySessions) {
            return new PlanItem(clazzId, courseId, courseName, teacherId, null, weeklySessions, 1,
                    TimePreference.ANY);
        }

        /** 指定时间要求的教学计划项 */
        public static PlanItem at(Integer clazzId, Integer courseId, String courseName,
                                  Integer teacherId, int weeklySessions, TimePreference pref) {
            return new PlanItem(clazzId, courseId, courseName, teacherId, null, weeklySessions, 1, pref);
        }

        boolean allows(int slotOfDay, int slotsPerDay) {
            return switch (timePreference) {
                case ANY -> true;
                case MORNING -> slotOfDay < slotsPerDay / 2;
                case AFTERNOON -> slotOfDay >= slotsPerDay / 2;
            };
        }
    }

    /**
     * 可开关的排课规则。算法本身不内置任何教学偏好，这两条都以显式参数给出，
     * 调用方可以按学校要求打开或关闭：
     * <ul>
     *   <li>spreadEvenly —— 单班每日课数尽量均匀（默认开）</li>
     *   <li>distinctDaysPerCourse —— 同一门课的多次课不排在同一天（默认开）</li>
     * </ul>
     */
    public record Rules(boolean spreadEvenly, boolean distinctDaysPerCourse) {

        /** 默认：均匀分布 + 同课不同天 */
        public static Rules defaults() {
            return new Rules(true, true);
        }

        /** 只保留硬约束（同班/同师/同教室不冲突），不做任何教学安排优化 */
        public static Rules none() {
            return new Rules(false, false);
        }

        /** 只要求均匀分布 */
        public static Rules evenlyOnly() {
            return new Rules(true, false);
        }
    }

    /** 教室 */
    public record Room(Integer roomId, String roomName, int capacity) {
    }
}
