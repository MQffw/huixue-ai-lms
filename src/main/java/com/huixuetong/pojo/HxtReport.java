package com.huixuetong.pojo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学情分析报告（hxt_report）
 */
@Data
public class HxtReport {
    private Integer id;
    /** 1班级 2课程 3个人 */
    private Integer reportType;
    private Integer targetId;
    private String title;
    private String content;
    private String paramsJson;
    private Integer generatedBy;
    private LocalDateTime createTime;

    // 展示
    private String targetName;
    private String generatorName;
}
