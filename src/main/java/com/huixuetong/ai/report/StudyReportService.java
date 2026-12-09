package com.huixuetong.ai.report;

import com.huixuetong.config.ChatClientConfig;
import com.huixuetong.mapper.*;
import com.huixuetong.pojo.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;

/**
 * 学情分析报告：班级 / 课程 / 个人三类，AI 生成正文（失败用模板兜底），支持 docx 导出。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StudyReportService {

    private final ReportMapper reportMapper;
    private final ClazzMapper clazzMapper;
    private final CourseMapper courseMapper;
    private final StudentMapper studentMapper;
    private final ChatClientConfig chatClientConfig;

    public HxtReport generate(Integer reportType, Integer targetId, Integer generatedBy) {
        String title;
        String targetName;
        String dataText;

        switch (reportType == null ? -1 : reportType) {
            case 1 -> { // 班级
                Clazz c = clazzMapper.getById(targetId);
                targetName = c == null ? ("班级" + targetId) : c.getName();
                title = targetName + " 学情分析报告";
                dataText = buildClazzText(reportMapper.clazzReportData(targetId));
            }
            case 2 -> { // 课程
                Course co = courseMapper.getById(targetId);
                targetName = co == null ? ("课程" + targetId) : co.getName();
                title = targetName + " 学情分析报告";
                dataText = buildCourseText(reportMapper.courseReportData(targetId));
            }
            case 3 -> { // 个人
                Student st = studentMapper.getById(targetId);
                targetName = st == null ? ("学生" + targetId) : st.getName();
                title = targetName + " 学情分析报告";
                dataText = buildStudentText(st,
                        reportMapper.studentScores(targetId),
                        reportMapper.studentAttendance(targetId),
                        reportMapper.studentWarnings(targetId));
            }
            default -> throw new IllegalArgumentException("报告类型无效，只能是 1班级 2课程 3个人");
        }

        String content = aiAnalyze(title, dataText);

        HxtReport report = new HxtReport();
        report.setReportType(reportType);
        report.setTargetId(targetId);
        report.setTitle(title);
        report.setContent(content);
        report.setGeneratedBy(generatedBy);
        report.setTargetName(targetName);
        reportMapper.insert(report);
        log.info("学情报告生成: id={}, type={}, target={}", report.getId(), reportType, targetId);
        return report;
    }

    public byte[] exportDocx(HxtReport report) {
        try (XWPFDocument doc = new XWPFDocument()) {
            // 标题
            XWPFParagraph tp = doc.createParagraph();
            tp.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun tr = tp.createRun();
            tr.setText(report.getTitle());
            tr.setBold(true);
            tr.setFontSize(18);

            // 分隔
            doc.createParagraph();

            // 正文（按行）
            String[] lines = report.getContent() == null
                    ? new String[0] : report.getContent().split("\n");
            for (String line : lines) {
                XWPFParagraph p = doc.createParagraph();
                XWPFRun run = p.createRun();
                run.setText(line.trim());
                run.setFontSize(11);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("docx 导出失败: " + e.getMessage(), e);
        }
    }

    // ==================== AI 生成 ====================

    private String aiAnalyze(String title, String dataText) {
        String prompt = "你是教务系统的学情分析助手。请根据以下数据，用中文写一份简洁的分析报告（300 字以内），"
                + "包含「现状概述、存在问题、改进建议」三部分，语言客观、不要使用 Markdown 符号：\n\n" + dataText;
        try {
            String s = chatClientConfig.getChatClient(null).prompt()
                    .user(prompt).call().content();
            if (s != null && !s.isBlank()) {
                return "【" + title + "】\n\n" + s.trim();
            }
        } catch (Exception e) {
            log.warn("AI 生成报告失败，降级为模板: {}", e.getMessage());
        }
        return templateAnalysis(title, dataText);
    }

    private String templateAnalysis(String title, String dataText) {
        StringBuilder sb = new StringBuilder();
        sb.append("【").append(title).append("】\n\n");
        sb.append("一、现状概述\n").append(dataText).append("\n\n");
        sb.append("二、存在问题\n根据以上数据，建议重点关注平均分偏低、不及格科目较多、出勤异常或存在未处理预警的学生。\n\n");
        sb.append("三、改进建议\n1. 对薄弱学生安排针对性辅导；2. 加强课堂出勤管理；3. 及时跟进学业预警。\n");
        return sb.toString();
    }

    // ==================== 数据拼装 ====================

    private String buildClazzText(List<Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty()) return "该班级暂无学生数据。";
        StringBuilder sb = new StringBuilder("班级学生概况（共 ").append(rows.size()).append(" 人）：\n");
        for (Map<String, Object> r : rows) {
            sb.append("- ").append(r.get("name")).append("(").append(r.get("no")).append(")：")
              .append("平均分 ").append(ov(r.get("avgScore")))
              .append("，不及格 ").append(r.get("failCnt")).append(" 门")
              .append("，旷课 ").append(r.get("absentCnt")).append(" 次")
              .append("，未处理预警 ").append(r.get("warnCnt")).append(" 条\n");
        }
        return sb.toString();
    }

    private String buildCourseText(List<Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty()) return "该课程暂无考试与成绩数据。";
        StringBuilder sb = new StringBuilder("课程考试统计：\n");
        for (Map<String, Object> r : rows) {
            sb.append("- ").append(r.get("examName"))
              .append("：参加 ").append(r.get("cnt")).append(" 人")
              .append("，平均 ").append(ov(r.get("avgScore")))
              .append("，最低 ").append(ov(r.get("minScore")))
              .append("，最高 ").append(ov(r.get("maxScore"))).append("\n");
        }
        return sb.toString();
    }

    private String buildStudentText(Student st, List<Map<String, Object>> scores,
                                    List<Map<String, Object>> att, List<Map<String, Object>> warns) {
        StringBuilder sb = new StringBuilder();
        sb.append("学生：").append(st == null ? "" : st.getName())
          .append(st == null || st.getNo() == null ? "" : "(" + st.getNo() + ")").append("\n\n");

        sb.append("成绩明细：\n");
        if (scores == null || scores.isEmpty()) {
            sb.append("暂无成绩记录\n");
        } else {
            for (Map<String, Object> s : scores) {
                sb.append("- ").append(s.get("examName")).append("：").append(ov(s.get("score"))).append(" 分\n");
            }
        }

        sb.append("\n考勤概况：\n");
        if (att == null || att.isEmpty()) {
            sb.append("暂无考勤记录\n");
        } else {
            int absent = 0, normal = 0;
            for (Map<String, Object> a : att) {
                int status = a.get("status") instanceof Number n ? n.intValue() : 0;
                if (status == 5) absent++;
                if (status == 1) normal++;
            }
            sb.append("共 ").append(att.size()).append(" 条考勤，正常 ").append(normal)
              .append(" 次，旷课 ").append(absent).append(" 次\n");
        }

        sb.append("\n学业预警：\n");
        if (warns == null || warns.isEmpty()) {
            sb.append("无预警\n");
        } else {
            for (Map<String, Object> w : warns) {
                sb.append("- ").append(w.get("title")).append("：").append(w.get("detail")).append("\n");
            }
        }
        return sb.toString();
    }

    private static String ov(Object v) {
        return v == null ? "-" : String.valueOf(v);
    }
}
