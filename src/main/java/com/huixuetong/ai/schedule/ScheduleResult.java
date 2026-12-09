package com.huixuetong.ai.schedule;

import java.util.List;

/**
 * 一键排课输出：可行性 + 课表明细 + 质量指标。
 * <p>
 * feasible=false 时 message 是可直接回显给管理员的中文原因（容量不足、教师课时超限等）。
 */
public record ScheduleResult(
        boolean feasible,
        String message,
        List<Assignment> assignments,
        Metrics metrics) {

    public static ScheduleResult infeasible(String message) {
        return new ScheduleResult(false, message, List.of(), Metrics.EMPTY);
    }

    /** 一条排课结果：某班某课在星期 day 的第 slotOfDay 大节、教室 roomId */
    public record Assignment(
            Integer clazzId,
            String clazzName,
            Integer courseId,
            String courseName,
            Integer teacherId,
            Integer roomId,
            int slotIndex,
            int day,
            int slotOfDay,
            int lengthSlots,
            /** 周次类型：3=全周 1=单周 2=双周 */
            int weekParity) {

        /** 该周次是否包含第 week 个教学周（week 从 1 开始） */
        public boolean coversWeek(int week) {
            int bit = week % 2 == 1 ? 1 : 2;
            return (weekParity & bit) != 0;
        }

        public String weekParityLabel() {
            return switch (weekParity) {
                case 1 -> "单周";
                case 2 -> "双周";
                default -> "全周";
            };
        }
    }

    /**
     * @param capacityUsage  教室利用率 = 已用格数 / (20 格 × 教室数)
     * @param minDaily       单班每日最少课数
     * @param maxDaily       单班每日最多课数
     * @param dailyVariance  单班每日课数的平均方差，越小越均匀
     * @param restarts       贪心失败后重启的次数（越大说明约束越紧）
     */
    public record Metrics(
            int totalSessions,
            int usedSlots,
            double capacityUsage,
            int minDaily,
            int maxDaily,
            double dailyVariance,
            int restarts) {
        public static final Metrics EMPTY = new Metrics(0, 0, 0, 0, 0, 0, 0);
    }
}
