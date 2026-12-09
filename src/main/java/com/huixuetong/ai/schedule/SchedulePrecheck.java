package com.huixuetong.ai.schedule;

/**
 * 排课前的饱和度体检：先算清楚「资源够不够」，再决定要不要开排。
 * <p>
 * 三个比率都以「20 格」为分母：
 * <ul>
 *   <li>teacherRate —— 课时最重的教师占用了几成格位（≥ 安全线则不排，因为该教师已无空档）</li>
 *   <li>roomRate    —— 教室格位需求占全部可用格位的比例（≥ 安全线则不排，因为没有腾挪空间）</li>
 *   <li>classRate   —— 课时最满的班级占用了几成格位（仅提示，不拦截）</li>
 * </ul>
 * ok=false 时 message 直接可回显给管理员，并给出「还需要几间教室 / 哪位教师超限」。
 */
public record SchedulePrecheck(
        boolean ok,
        double teacherRate,
        double roomRate,
        double classRate,
        int maxTeacherLoad,
        int maxClassLoad,
        int totalSlotNeed,
        int capacity,
        int roomCount,
        double threshold,
        String message) {

    public static SchedulePrecheck blocked(String message) {
        return new SchedulePrecheck(false, 0, 0, 0, 0, 0, 0, 0, 0, 0, message);
    }

    /** 追加说明（如课时核对结论），其余指标不变 */
    public SchedulePrecheck withMessage(String extra) {
        if (extra == null || extra.isEmpty()) {
            return this;
        }
        return new SchedulePrecheck(ok, teacherRate, roomRate, classRate, maxTeacherLoad, maxClassLoad,
                totalSlotNeed, capacity, roomCount, threshold, message + "；" + extra);
    }
}
