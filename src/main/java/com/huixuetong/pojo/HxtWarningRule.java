package com.huixuetong.pojo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 学业预警规则（hxt_warning_rule）
 */
@Data
public class HxtWarningRule {
    private Integer id;
    private String ruleCode;
    private String ruleName;
    /** attendance_absent / attendance_rate / score_fail / score_avg */
    private String metric;
    /** >= / < / <= */
    private String operator;
    private BigDecimal threshold;
    /** WARN / DANGER */
    private String level;
    private Integer enabled;
    private LocalDateTime createTime;
}
