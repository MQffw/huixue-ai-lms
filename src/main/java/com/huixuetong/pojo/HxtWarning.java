package com.huixuetong.pojo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学业预警（hxt_warning）
 */
@Data
public class HxtWarning {
    private Integer id;
    private Integer studentId;
    private Integer ruleId;
    /** WARN / DANGER */
    private String level;
    private String title;
    private String detail;
    /** 0未处理 1已处理 2已忽略 */
    private Integer status;
    private Integer handleEmpId;
    private LocalDateTime handleTime;
    private String handleRemark;
    private LocalDateTime createTime;

    // ===== 展示字段 =====
    private String studentName;
    private String studentNo;
    private Integer clazzId;
    private String clazzName;
    private String ruleName;
    private String handleEmpName;
}
