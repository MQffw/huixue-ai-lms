package com.huixuetong.ai.service;

import com.huixuetong.config.ChatClientConfig;
import com.huixuetong.mapper.AttendanceMapper;
import com.huixuetong.mapper.ClazzMapper;
import com.huixuetong.pojo.Clazz;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 定时 Agent 服务
 * 每周一 8:00 生成教务周报（数据源：考勤）
 * <p>
 * 原「违纪异常检查」任务随违纪模块（violation_log）下线一并移除。
 */
@Slf4j
@Component
public class ScheduledAgentService {

    @Autowired
    private ChatClientConfig chatClientConfig;

    @Autowired
    private AttendanceMapper attendanceMapper;

    @Autowired
    private ClazzMapper clazzMapper;

    @Scheduled(cron = "0 0 8 * * MON")
    public void generateWeeklyReport() {
        log.info("===== 开始生成教务周报 =====");
        try {
            LocalDate today = LocalDate.now();
            LocalDate weekStart = today.minusDays(7);

            StringBuilder data = new StringBuilder();
            data.append("周期：").append(weekStart).append(" 至 ").append(today).append("\n");

            List<Clazz> clazzList = clazzMapper.listAll();
            if (clazzList.isEmpty()) {
                data.append("本周暂无班级数据\n");
            }
            for (Clazz clazz : clazzList) {
                List<Map<String, Object>> stats =
                        attendanceMapper.countByStatusBetween(clazz.getId(), weekStart, today);
                long total = stats.stream()
                        .mapToLong(r -> ((Number) r.get("count")).longValue())
                        .sum();
                long absent = stats.stream()
                        .filter(r -> ((Number) r.get("status")).intValue() == 5)
                        .mapToLong(r -> ((Number) r.get("count")).longValue())
                        .sum();
                data.append(clazz.getName()).append("：考勤记录").append(total)
                    .append("条，其中旷课").append(absent).append("次\n");
            }

            String prompt = "请根据以下考勤数据生成教务周报，指出需要关注的班级与建议：\n" + data;
            ChatClient chatClient = chatClientConfig.getChatClient(chatClientConfig.defaultModelType());
            String report = chatClient.prompt().user(prompt).call().content();

            log.info("===== 教务周报 ====\n{}", report);
        } catch (Exception e) {
            log.error("教务周报生成失败", e);
        }
    }
}
