package com.huixuetong.ai.tool;

import com.huixuetong.mapper.*;
import com.huixuetong.pojo.*;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeSet;

/**
 * 考勤 / 成绩 域 Tool（7 个）
 */
@Component
public class AffairsTools {

    @Autowired
    private AttendanceMapper attendanceMapper;
    @Autowired
    private ScoreMapper scoreMapper;
    @Autowired
    private ExamMapper examMapper;
    @Autowired
    private StudentMapper studentMapper;
    @Autowired
    private ClazzMapper clazzMapper;

    @Autowired
    private com.huixuetong.security.scope.ScopeHelper scopeHelper;

    @Autowired
    private TermMapper termMapper;
    @Autowired
    private CourseScheduleMapper scheduleMapper;
    @Autowired
    private EmpMapper empMapper;

    // ========== 考勤（4） ==========

    /**
     * 按学生查考勤记录
     */
    @Tool(description = """
            查询指定学生的考勤记录。
            参数：studentId（整数，必填）
            返回：每行 "yyyy-MM-dd：状态(备注)"；无记录返回 "该学生暂无考勤记录"
            """)
    public String getStudentAttendance(Integer studentId) {
        Integer self = scopeHelper.currentStudentId();
        if (self != null) {
            studentId = self;
        } else if (!scopeHelper.canSeeStudent(studentId)) {
            return "该学生不在你负责的班级范围内，无法查询";
        }
        List<Attendance> list = attendanceMapper.findByStudentId(studentId);
        if (list.isEmpty()) return "该学生暂无考勤记录";
        Student s = studentMapper.getById(studentId);
        String name = s != null ? s.getName() : "ID=" + studentId;
        StringBuilder sb = new StringBuilder(name + "的考勤记录（最近" + list.size() + "条）：\n");
        for (Attendance a : list) {
            sb.append(a.getAttendDate()).append("：").append(formatAttendStatus(a.getStatus()));
            if (a.getRemark() != null) sb.append("（").append(a.getRemark()).append("）");
            sb.append("\n");
        }
        return sb.toString();
    }

    /**
     * 按班级+日期查考勤
     */
    @Tool(description = """
            查询指定班级某天的考勤情况（全学生）。
            参数：
              - clazzId: 班级ID（整数，必填）
              - dateStr: 日期 yyyy-MM-dd（可缺省，默认今天）
            返回：每行 "学生名：状态(备注)"，末尾汇总 "正常N人，旷课N人，共N人"
            """)
    public String getClassAttendance(Integer clazzId, String dateStr) {
        if (scopeHelper.isStudent()) return "学生账号无班级统计权限";
        if (!scopeHelper.canSeeClazz(clazzId)) return "该班级不在你的负责范围内";
        LocalDate date = (dateStr != null && !dateStr.isEmpty()) ? LocalDate.parse(dateStr) : LocalDate.now();
        List<Attendance> list = attendanceMapper.findByClazzIdAndDate(clazzId, date);
        if (list.isEmpty()) return date + "该班级没有考勤记录";
        Clazz clazz = clazzMapper.getById(clazzId);
        String clazzName = clazz != null ? clazz.getName() : "ID=" + clazzId;
        StringBuilder sb = new StringBuilder(clazzName + " " + date + " 考勤情况：\n");
        int normalCount = 0, absentCount = 0;
        for (Attendance a : list) {
            sb.append(a.getStudentName()).append("：").append(formatAttendStatus(a.getStatus()));
            if (a.getRemark() != null) sb.append("（").append(a.getRemark()).append("）");
            sb.append("\n");
            if (a.getStatus() == 1) normalCount++;
            if (a.getStatus() == 5) absentCount++;
        }
        sb.append("\n正常").append(normalCount).append("人，旷课").append(absentCount).append("人，共").append(list.size()).append("人");
        return sb.toString();
    }

    /**
     * 按班查出勤率
     */
    @Tool(description = """
            查询某班级本月的出勤率统计。
            参数：clazzId（整数，必填）
            返回：从月初到今天的出勤率 %、各状态次数；无数据返回 "该班级本月暂无考勤数据"
            """)
    public String getAttendanceRate(Integer clazzId) {
        if (scopeHelper.isStudent()) return "学生账号无班级统计权限";
        if (!scopeHelper.canSeeClazz(clazzId)) return "该班级不在你的负责范围内";
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.withDayOfMonth(1);
        List<Map<String, Object>> stats = attendanceMapper.countByStatusBetween(clazzId, startDate, today);
        if (stats.isEmpty()) return "该班级本月暂无考勤数据";
        Map<Integer, Long> statusCount = new HashMap<>();
        long total = 0;
        for (Map<String, Object> row : stats) {
            Integer status = ((Number) row.get("status")).intValue();
            Long count = ((Number) row.get("count")).longValue();
            statusCount.put(status, count);
            total += count;
        }
        Clazz clazz = clazzMapper.getById(clazzId);
        String clazzName = clazz != null ? clazz.getName() : "ID=" + clazzId;
        long normal = statusCount.getOrDefault(1, 0L);
        double rate = total > 0 ? (normal * 100.0 / total) : 0;
        return clazzName + "本月出勤统计（" + startDate + "至" + today + "）：\n"
                + "总记录" + total + "条，正常" + normal + "条，出勤率" + String.format("%.1f%%", rate) + "\n"
                + "迟到" + statusCount.getOrDefault(2, 0L) + "次，早退" + statusCount.getOrDefault(3, 0L)
                + "次，请假" + statusCount.getOrDefault(4, 0L) + "次，旷课" + statusCount.getOrDefault(5, 0L) + "次";
    }

    /**
     * 查某天考勤异常学生
     */
    @Tool(description = """
            查询某天考勤异常（迟到/早退/请假/旷课）的学生列表。
            参数：dateStr yyyy-MM-dd（可缺省默认今天）
            返回：每行 "学生名（班级）：状态(备注)"；无异常返回 "X 所有学生考勤正常，无异常记录"
            """)
    public String getAbnormalAttendance(String dateStr) {
        if (scopeHelper.isStudent()) return "学生账号无班级统计权限";
        LocalDate date = (dateStr != null && !dateStr.isEmpty()) ? LocalDate.parse(dateStr) : LocalDate.now();
        List<Attendance> list = attendanceMapper.findAbnormalByDate(date);
        if (list == null || list.isEmpty()) return date + " 所有学生考勤正常，无异常记录";
        StringBuilder sb = new StringBuilder(date + " 考勤异常学生共" + list.size() + "人：\n");
        for (Attendance a : list) {
            sb.append(a.getStudentName() != null ? a.getStudentName() : "学生" + a.getStudentId())
              .append("（").append(a.getClazzName() != null ? a.getClazzName() : "未知班级").append("）")
              .append("：").append(formatAttendStatus(a.getStatus()));
            if (a.getRemark() != null) sb.append("（").append(a.getRemark()).append("）");
            sb.append("\n");
        }
        return sb.toString();
    }

    // ========== 成绩（3） ==========

    /**
     * 按学生查成绩
     */
    @Tool(description = """
            查询指定学生的全部成绩记录。
            参数：studentId（整数，必填）
            返回：每行 "考试名：X分（第N名） 备注"；无记录返回 "该学生暂无成绩记录"
            """)
    public String getStudentScores(Integer studentId) {
        Integer self = scopeHelper.currentStudentId();
        if (self != null) {
            studentId = self;
        } else if (!scopeHelper.canSeeStudent(studentId)) {
            return "该学生不在你负责的班级范围内，无法查询";
        }
        List<Score> list = scoreMapper.findByStudentId(studentId);
        if (list.isEmpty()) return "该学生暂无成绩记录";
        Student s = studentMapper.getById(studentId);
        String name = s != null ? s.getName() : "ID=" + studentId;
        StringBuilder sb = new StringBuilder(name + "的成绩记录：\n");
        for (Score sc : list) {
            sb.append(sc.getExamName()).append("：").append(sc.getScore()).append("分");
            if (sc.getRank() != null) sb.append("（第").append(sc.getRank()).append("名）");
            if (sc.getRemark() != null) sb.append(" ").append(sc.getRemark());
            sb.append("\n");
        }
        return sb.toString();
    }

    /**
     * 按考试查班级平均分
     */
    @Tool(description = """
            查询某次考试的全班成绩统计。
            参数：examId（整数，必填）
            返回：参考人数、平均分、最高分、最低分、不及格人数；无成绩返回 "X暂无成绩数据"
            """)
    public String getClassAvgScore(Integer examId) {
        if (scopeHelper.isStudent()) return "学生账号无班级统计权限";
        if (!scopeHelper.canSeeExam(examId)) return "该考试不在你的负责范围内";
        Exam exam = examMapper.getById(examId);
        String examName = exam != null ? exam.getName() : "ID=" + examId;
        Map<String, Object> stats = scoreMapper.getExamStats(examId);
        if (stats == null || stats.get("total_count") == null) return examName + "暂无成绩数据";
        long totalCount = ((Number) stats.get("total_count")).longValue();
        if (totalCount == 0) return examName + "暂无成绩数据";
        return examName + "成绩统计：\n"
                + "参考人数" + totalCount + "人，平均分" + String.format("%.1f", ((Number) stats.get("avg_score")).doubleValue())
                + "，最高分" + stats.get("max_score") + "，最低分" + stats.get("min_score")
                + "，不及格" + stats.get("fail_count") + "人";
    }

    /**
     * 按考试查排名
     */
    @Tool(description = """
            查询某次考试的班级排名（按分数降序）。
            参数：examId（整数，必填）
            返回：每行 "N. 姓名：X分（备注）"；无成绩返回 "该考试暂无成绩数据"
            """)
    public String getExamRanking(Integer examId) {
        if (scopeHelper.isStudent()) return "学生账号无班级统计权限";
        if (!scopeHelper.canSeeExam(examId)) return "该考试不在你的负责范围内";
        List<Score> list = scoreMapper.findByExamId(examId);
        if (list.isEmpty()) return "该考试暂无成绩数据";
        Exam exam = examMapper.getById(examId);
        String examName = exam != null ? exam.getName() : "ID=" + examId;
        StringBuilder sb = new StringBuilder(examName + "成绩排名：\n");
        int rank = 1;
        for (Score sc : list) {
            sb.append(rank++).append(". ").append(sc.getStudentName())
              .append("：").append(sc.getScore()).append("分");
            if (sc.getRemark() != null) sb.append("（").append(sc.getRemark()).append("）");
            sb.append("\n");
        }
        return sb.toString();
    }

    // ========== 课表（1） ==========

    /** 大节时间与节次文案 */
    private static final Map<String, String[]> SLOT_TEXT = Map.of(
            "08:00", new String[]{"08:00-09:40", "1-2"},
            "10:00", new String[]{"10:00-11:40", "3-4"},
            "14:00", new String[]{"14:00-15:40", "5-6"},
            "16:00", new String[]{"16:00-17:40", "7-8"});

    private static final String[] WEEK_LABEL = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};

    /**
     * 本人课表：学生=所在班级，教师=本人授课。
     * <p>「我的课表」这类问题必须走这个工具，不要用 SQL 兜底自行拼条件。
     */
    @Tool(description = """
            查询「当前登录用户本人」的课表，是回答"我的课表 / 我今天有什么课 / 本周课表"的唯一入口。
            学生 → 所在班级的课表；教师 → 本人授课的课表。
            参数（都可省略）：
              - week: 教学周次 1~18，只看这一周
              - dateStr: 具体日期 yyyy-MM-dd，只看这一天
            返回：按星期分组，每行「时间（节次） 课程 · 班级 · 教室 · 上课周次」；没课时直接返回"没有课"。
            不要用它查别人的课表；管理员账号没有个人课表，需要看某个班或某位老师请用班级/教师工具。
            """)
    public String getMyTimetable(Integer week, String dateStr) {
        HxtTerm term = termMapper.findCurrent();
        if (term == null) return "系统还没有设置当前学期，暂时查不到课表。";
        java.time.LocalDate anchor = term.getBeginDate()
                .minusDays(term.getBeginDate().getDayOfWeek().getValue() - 1L);

        List<CourseSlot> slots = new ArrayList<>();
        String who;

        Integer selfStudent = scopeHelper.currentStudentId();
        if (selfStudent != null) {
            Student s = studentMapper.getById(selfStudent);
            if (s == null) return "查不到你的学生档案，请联系管理员。";
            if (s.getClazzId() == null) {
                return "你的账号还没有绑定班级，暂时无法生成个人课表；请联系班主任确认班级后再查。";
            }
            Clazz c = clazzMapper.getById(s.getClazzId());
            who = s.getName() + (c != null ? "（" + c.getName() + "）" : "");
            for (CourseSchedule cs : scheduleMapper.findByClazzIdAndTerm(s.getClazzId(), term.getId())) {
                int w = weekNo(anchor, cs.getClassDate());
                if (w < 1) continue;
                slots.add(new CourseSlot(cs.getClassDate().getDayOfWeek().getValue() - 1,
                        hm(cs.getStartTime()), w, cs.getCourseName(), cs.getClazzName(),
                        cs.getTeacherName(), cs.getRoom()));
            }
        } else if (scopeHelper.isTeacher()) {
            Integer uid = com.huixuetong.utils.CurrentHolder.getId();
            Emp emp = empMapper.getById(uid);
            who = emp != null ? emp.getName() : "你";
            for (Map<String, Object> r : scheduleMapper.findTeacherTimetable(uid, term.getId(), null)) {
                int w = ((Number) r.getOrDefault("week_no", 0)).intValue();
                if (w < 1) continue;
                slots.add(new CourseSlot(((Number) r.get("day_idx")).intValue(),
                        String.valueOf(r.get("start_hm")), w,
                        String.valueOf(r.get("course_name")), String.valueOf(r.get("clazz_name")),
                        null, r.get("room_name") == null ? null : String.valueOf(r.get("room_name"))));
            }
        } else {
            return "管理员账号没有个人课表。想看课表请告诉我班级名称或教师姓名，我来查对应的课表。";
        }

        // 过滤：某一天优先于某一周
        boolean byDate = dateStr != null && !dateStr.isBlank();
        if (byDate) {
            LocalDate d;
            try {
                d = LocalDate.parse(dateStr.trim());
            } catch (Exception e) {
                return "日期格式不对，请用 yyyy-MM-dd，例如 2026-12-02。";
            }
            int w = weekNo(anchor, d);
            int day = d.getDayOfWeek().getValue() - 1;
            slots.removeIf(s -> s.week() != w || s.day() != day);
        } else if (week != null) {
            slots.removeIf(s -> s.week() != week);
        }

        if (slots.isEmpty()) {
            if (byDate) return who + " 在 " + dateStr.trim() + " 没有课。";
            if (week != null) return who + " 第 " + week + " 周没有课。";
            return who + " 本学期没有查到排课记录。";
        }

        // 同一天同一节同一门课的多周合并成一条，避免"第3周/第5周..."刷屏
        Map<String, CourseSlot> head = new LinkedHashMap<>();
        Map<String, TreeSet<Integer>> weeks = new LinkedHashMap<>();
        for (CourseSlot s : slots) {
            String key = s.day() + "|" + s.startHm() + "|" + s.course() + "|" + s.clazz() + "|" + s.room();
            head.putIfAbsent(key, s);
            weeks.computeIfAbsent(key, k -> new TreeSet<>()).add(s.week());
        }
        List<String> keys = new ArrayList<>(head.keySet());
        keys.sort(Comparator.comparingInt((String k) -> head.get(k).day())
                .thenComparing(k -> head.get(k).startHm()));

        StringBuilder sb = new StringBuilder();
        sb.append(who).append(" · ").append(term.getName()).append(" 课表");
        if (byDate) {
            sb.append(" · ").append(dateStr.trim());
        } else if (week != null) {
            sb.append(" · 第").append(week).append("周");
        } else {
            sb.append(" · 整学期");
        }
        sb.append("\n");

        int curDay = -1;
        for (String k : keys) {
            CourseSlot s = head.get(k);
            if (s.day() != curDay) {
                curDay = s.day();
                sb.append("\n").append(WEEK_LABEL[curDay]).append("\n");
            }
            String[] t = SLOT_TEXT.getOrDefault(s.startHm(), new String[]{s.startHm(), ""});
            sb.append("  ").append(t[0]).append(t[1].isEmpty() ? "" : "（" + t[1] + "节）").append("  ")
              .append(s.course());
            if (s.clazz() != null) sb.append(" · ").append(s.clazz());
            if (s.teacher() != null) sb.append(" · ").append(s.teacher());
            if (s.room() != null && !s.room().isBlank()) sb.append(" · ").append(s.room());
            sb.append(" · ").append(weekLabel(weeks.get(k)));
            sb.append("\n");
        }
        sb.append("\n共 ").append(keys.size()).append(" 个上课时段。");
        return sb.toString();
    }

    private static int weekNo(LocalDate anchor, LocalDate date) {
        return (int) (ChronoUnit.DAYS.between(anchor, date) / 7) + 1;
    }

    private static String hm(LocalTime t) {
        return t == null ? "" : String.format("%02d:%02d", t.getHour(), t.getMinute());
    }

    /** 周次文案：第 5 周 / 第 3-17 周(单) / 第 4-18 周(双) / 第 3,5,7 周 */
    private static String weekLabel(TreeSet<Integer> weeks) {
        int from = weeks.first();
        int to = weeks.last();
        if (from == to) return "第" + from + "周";
        boolean allOdd = weeks.stream().allMatch(w -> w % 2 == 1);
        boolean allEven = weeks.stream().allMatch(w -> w % 2 == 0);
        int half = (to - from) / 2 + 1;
        if (allOdd && weeks.size() == half) return "第" + from + "-" + to + "周(单)";
        if (allEven && weeks.size() == half) return "第" + from + "-" + to + "周(双)";
        if (weeks.size() == to - from + 1) return "第" + from + "-" + to + "周";
        StringJoiner sj = new StringJoiner(",");
        int i = 0;
        for (Integer w : weeks) {
            if (i++ >= 6) {
                sj.add("…");
                break;
            }
            sj.add(String.valueOf(w));
        }
        return "第" + sj + "周";
    }

    private record CourseSlot(int day, String startHm, int week, String course,
                              String clazz, String teacher, String room) {
    }

    private String formatAttendStatus(Integer status) {
        if (status == null) return "未知";
        return switch (status) {
            case 1 -> "正常";
            case 2 -> "迟到";
            case 3 -> "早退";
            case 4 -> "请假";
            case 5 -> "旷课";
            default -> "未知";
        };
    }
}
