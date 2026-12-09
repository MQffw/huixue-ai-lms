package com.huixuetong.ai.warning;

import com.huixuetong.mapper.*;
import com.huixuetong.pojo.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 学业预警扫描服务
 * <p>
 * 4 个指标：缺勤次数、出勤率、不及格科目数、平均分。
 * 命中规则且同学生同规则无未处理预警时，生成预警并给班主任 + 学生各发一条站内信。
 * <p>
 * 触发方式：定时 cron（{@link #scheduledScan}）+ 管理员/教师手动 {@link #scanAll()}。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WarningScanService {

    private final WarningRuleMapper ruleMapper;
    private final WarningMapper warningMapper;
    private final MessageMapper messageMapper;
    private final StudentMapper studentMapper;
    private final ClazzMapper clazzMapper;

    /** 每天 08:00 自动扫描 */
    @org.springframework.scheduling.annotation.Scheduled(cron = "0 0 8 * * *")
    public void scheduledScan() {
        try {
            int n = scanAll();
            log.info("定时学业预警扫描完成，新增预警 {} 条", n);
        } catch (Exception e) {
            log.error("定时学业预警扫描失败", e);
        }
    }

    /** 手动扫描（全量），返回新增预警条数 */
    public int scanAll() {
        List<HxtWarningRule> rules = ruleMapper.listEnabled();
        if (rules.isEmpty()) {
            return 0;
        }

        List<Student> students = studentMapper.findAll();
        if (students == null || students.isEmpty()) {
            return 0;
        }

        Map<Integer, Integer> absent = toIntMap(warningMapper.countAbsent());
        Map<Integer, int[]> rate = toRateMap(warningMapper.attendanceRate());
        Map<Integer, BigDecimal> avg = new HashMap<>();
        Map<Integer, Integer> fail = new HashMap<>();
        for (Map<String, Object> m : warningMapper.scoreStat()) {
            Integer sid = num(m.get("studentId"));
            if (sid == null) continue;
            avg.put(sid, dec(m.get("avgScore")));
            fail.put(sid, num(m.get("failCnt")));
        }

        int created = 0;
        for (Student stu : students) {
            Integer sid = stu.getId();
            for (HxtWarningRule rule : rules) {
                if (warningMapper.countOpen(sid, rule.getId()) > 0) {
                    continue; // 已有未处理同规则预警，跳过
                }
                String detail = evaluate(rule, sid, absent, rate, avg, fail);
                if (detail == null) {
                    continue;
                }
                createWarning(stu, rule, detail);
                created++;
            }
        }
        return created;
    }

    /** 返回命中时的详情文案，未命中返回 null */
    private String evaluate(HxtWarningRule rule, Integer sid,
                            Map<Integer, Integer> absent, Map<Integer, int[]> rate,
                            Map<Integer, BigDecimal> avg, Map<Integer, Integer> fail) {
        BigDecimal threshold = rule.getThreshold();
        switch (rule.getMetric()) {
            case "attendance_absent": {
                int cnt = absent.getOrDefault(sid, 0);
                return compare(cnt, rule.getOperator(), threshold)
                        ? "旷课 " + cnt + " 次" : null;
            }
            case "attendance_rate": {
                int[] r = rate.get(sid);
                if (r == null || r[1] == 0) return null;
                BigDecimal pct = BigDecimal.valueOf(r[0] * 100.0 / r[1])
                        .setScale(1, RoundingMode.HALF_UP);
                return compare(pct, rule.getOperator(), threshold)
                        ? "出勤率 " + pct + "%（正常 " + r[0] + "/" + r[1] + " 次）" : null;
            }
            case "score_fail": {
                int cnt = fail.getOrDefault(sid, 0);
                return compare(cnt, rule.getOperator(), threshold)
                        ? "不及格科目 " + cnt + " 门" : null;
            }
            case "score_avg": {
                BigDecimal a = avg.get(sid);
                if (a == null) return null;
                a = a.setScale(1, RoundingMode.HALF_UP);
                return compare(a, rule.getOperator(), threshold)
                        ? "平均分 " + a + " 分" : null;
            }
            default:
                return null;
        }
    }

    private void createWarning(Student stu, HxtWarningRule rule, String detail) {
        HxtWarning w = new HxtWarning();
        w.setStudentId(stu.getId());
        w.setRuleId(rule.getId());
        w.setLevel(rule.getLevel());
        w.setTitle(rule.getRuleName());
        w.setDetail(stu.getName() + "：" + detail);
        warningMapper.insert(w);

        // 通知班主任
        Integer masterId = masterIdOf(stu.getClazzId());
        if (masterId != null) {
            sendMessage(masterId, 1, "学业预警：" + stu.getName(),
                    rule.getRuleName() + "（" + detail + "），请及时关注处理。");
        }
        // 通知学生
        sendMessage(stu.getId(), 2, "学业预警提醒",
                "你触发了「" + rule.getRuleName() + "」预警：" + detail + "，请联系老师。");
    }

    private Integer masterIdOf(Integer clazzId) {
        if (clazzId == null) return null;
        Clazz clazz = clazzMapper.getById(clazzId);
        return clazz == null ? null : clazz.getMasterId();
    }

    private void sendMessage(Integer receiverId, Integer type, String title, String content) {
        HxtMessage m = new HxtMessage();
        m.setReceiverId(receiverId);
        m.setReceiverType(type);
        m.setTitle(title);
        m.setContent(content);
        messageMapper.insert(m);
    }

    // ==================== 工具 ====================

    private static boolean compare(BigDecimal value, String operator, BigDecimal threshold) {
        if (value == null || threshold == null) return false;
        int cmp = value.compareTo(threshold);
        return switch (operator) {
            case ">=" -> cmp >= 0;
            case ">" -> cmp > 0;
            case "<=" -> cmp <= 0;
            case "<" -> cmp < 0;
            case "=" -> cmp == 0;
            default -> false;
        };
    }

    private static boolean compare(int value, String operator, BigDecimal threshold) {
        return compare(BigDecimal.valueOf(value), operator, threshold);
    }

    private static Map<Integer, Integer> toIntMap(List<Map<String, Object>> rows) {
        Map<Integer, Integer> map = new HashMap<>();
        for (Map<String, Object> m : rows) {
            Integer sid = num(m.get("studentId"));
            if (sid != null) map.put(sid, num(m.get("cnt")));
        }
        return map;
    }

    private static Map<Integer, int[]> toRateMap(List<Map<String, Object>> rows) {
        Map<Integer, int[]> map = new HashMap<>();
        for (Map<String, Object> m : rows) {
            Integer sid = num(m.get("studentId"));
            if (sid != null) map.put(sid, new int[]{num(m.get("normalCnt")), num(m.get("total"))});
        }
        return map;
    }

    private static Integer num(Object v) {
        return v instanceof Number n ? n.intValue() : null;
    }

    private static BigDecimal dec(Object v) {
        return v instanceof BigDecimal b ? b : (v instanceof Number n ? BigDecimal.valueOf(n.doubleValue()) : null);
    }
}
