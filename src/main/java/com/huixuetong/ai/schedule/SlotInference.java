package com.huixuetong.ai.schedule;

import java.util.Random;

/**
 * 由「学时」反推排课参数：教学周数、单周大节、双周大节、以及具体的周次区间。
 * <p>
 * 管理员只填学时，其余由这里算。换算前提：1 个大节 = 2 学时；一门课一学期的
 * 总大节数 = 学时 ÷ 2，再按教学周数摊到每周。
 * <p>
 * 规则：
 * <ol>
 *   <li>周数不写死 16/18，从学期最大周数往下找，取第一个能让「每周大节数」落在整数或半数上的周数；</li>
 *   <li>整数 → 全周（单双周大节相等）；半数 → 单周多一节、双周少一节（如 2.5 → 单周 3、双周 2）；</li>
 *   <li>每周不足 1 大节（如 16 学时）→ 单周 1 节、双周 0 节，隔周上课；</li>
 *   <li>都凑不整时，按 16 周取最近的半档，差额会在课时核对里提示。</li>
 * </ol>
 * 周次区间：不强制从第 1 周开始，起点在 [1, 学期周数 - 周数 + 1] 内按种子随机，
 * <b>必须连续</b>；单周课起点取奇数周、双周课起点取偶数周，保证「单周课落在奇数周」
 * 这一语义不被起点打乱。种子由班级 + 课程决定，所以预览与落库得到同一区间。
 * <p>
 * 例如：64 学时 → 16 周、每周 2 大节；48 学时 → 16 周、单周 2 双周 1；
 * 80 学时 → 16 周、单周 3 双周 2；36 学时 → 18 周、每周 1 大节。
 */
public final class SlotInference {

    /** 一学期最多按 18 周摊（再长就缩短周数、提高每周节次） */
    private static final int MAX_WEEKS = 18;

    /** 每周最多 6 大节（12 学时），再多就不是正常课程了 */
    private static final int MAX_WEEKLY_SLOTS = 6;

    private SlotInference() {
    }

    /**
     * 不带随机起点（从第 1 周开始）的推算，供单测与不需要区间的场景使用。
     */
    public static Result of(Integer hours, int termWeeks) {
        return of(hours, termWeeks, 0L);
    }

    /**
     * @param hours     方案里填的总学时（理论 + 实验）
     * @param termWeeks 学期教学周数（hxt_term.weeks），用于限制上限
     * @param seed      起点随机种子，调用方传「班级 + 课程」的稳定哈希，保证预览与落库一致
     */
    public static Result of(Integer hours, int termWeeks, long seed) {
        int term = Math.max(termWeeks, 1);
        int maxWeeks = Math.min(term, MAX_WEEKS);
        int totalSlots = hours == null || hours <= 0 ? 0 : Math.round(hours / 2f);

        // 没填学时：兜底为每周 1 大节，尽量铺满常见教学周
        if (totalSlots <= 0) {
            return withWindow(Math.min(16, maxWeeks), 1, 1, maxWeeks, seed);
        }

        // 从大周数往小找：周数越大越贴近「整学期连续上课」
        for (int weeks = maxWeeks; weeks >= 1; weeks--) {
            double perWeek = totalSlots / (double) weeks;
            if (perWeek < 0.5 || perWeek > MAX_WEEKLY_SLOTS) {
                continue;
            }
            if (isHalfStep(perWeek)) {
                return withWindow(weeks, oddOf(perWeek), evenOf(perWeek), maxWeeks, seed);
            }
        }

        // 凑不整：按 16 周（或学期周数）取最近半档，差额交给课时核对提示
        int weeks = Math.min(16, maxWeeks);
        double perWeek = totalSlots / (double) weeks;
        perWeek = Math.max(0.5, Math.min(MAX_WEEKLY_SLOTS, Math.round(perWeek * 2) / 2.0));
        return withWindow(weeks, oddOf(perWeek), evenOf(perWeek), maxWeeks, seed);
    }

    private static int oddOf(double perWeek) {
        if (perWeek < 1) {
            return 1;
        }
        return (int) Math.ceil(perWeek);
    }

    private static int evenOf(double perWeek) {
        if (perWeek < 1) {
            return 0;
        }
        return (int) Math.floor(perWeek);
    }

    /** 在 [1, maxWeeks] 里选一个连续区间；单周起点奇数、双周起点偶数、全周任意 */
    private static Result withWindow(int span, int odd, int even, int maxWeeks, long seed) {
        int latest = maxWeeks - span + 1;
        int start;
        if (latest <= 1) {
            start = 1;
        } else {
            Random random = new Random(seed);
            if (odd > 0 && even > 0) {
                start = 1 + random.nextInt(latest);
            } else if (odd > 0) {
                int count = (latest + 1) / 2;
                start = 1 + 2 * random.nextInt(count);
            } else {
                int count = latest / 2;
                start = count <= 0 ? 2 : 2 + 2 * random.nextInt(count);
                if (start + span - 1 > maxWeeks) {
                    start = Math.max(2, start - 2);
                }
            }
        }
        return new Result(span, odd, even, start, start + span - 1);
    }

    private static boolean isHalfStep(double value) {
        return Math.abs(value * 2 - Math.round(value * 2)) < 1e-9;
    }

    /**
     * @param teachWeeks 教学周数（连续）
     * @param slotsOdd   单周每周大节
     * @param slotsEven  双周每周大节（全周时与 slotsOdd 相等）
     * @param weekFrom   起始教学周（1 起）
     * @param weekTo     结束教学周（含）
     */
    public record Result(int teachWeeks, int slotsOdd, int slotsEven, int weekFrom, int weekTo) {

        /** 区间内的奇数周个数 */
        public int oddWeeks() {
            int n = 0;
            for (int w = weekFrom; w <= weekTo; w++) {
                if (w % 2 == 1) {
                    n++;
                }
            }
            return n;
        }

        /** 区间内的偶数周个数 */
        public int evenWeeks() {
            int n = 0;
            for (int w = weekFrom; w <= weekTo; w++) {
                if (w % 2 == 0) {
                    n++;
                }
            }
            return n;
        }

        /** 折合学时 =（单周大节 × 奇数周数 + 双周大节 × 偶数周数）× 2 */
        public int plannedHours() {
            return (slotsOdd * oddWeeks() + slotsEven * evenWeeks()) * 2;
        }

        /** 是否每周都上 */
        public boolean wholeWeeks() {
            return slotsOdd > 0 && slotsOdd == slotsEven;
        }

        /** 该教学周是否上课（按奇偶层） */
        public boolean covers(int week) {
            if (week < weekFrom || week > weekTo) {
                return false;
            }
            return week % 2 == 1 ? slotsOdd > 0 : slotsEven > 0;
        }

        public String label() {
            if (slotsOdd > 0 && slotsEven > 0) {
                return slotsOdd == slotsEven ? "全周" : "单周 " + slotsOdd + " / 双周 " + slotsEven;
            }
            return slotsOdd > 0 ? "单周" : "双周";
        }

        public String windowLabel() {
            return weekFrom + "-" + weekTo + "周";
        }
    }
}
