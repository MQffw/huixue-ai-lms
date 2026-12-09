package com.huixuetong.pojo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 请假单（对应 hxt_leave）
 */
@Data
public class HxtLeave {
    private Integer id;
    private Integer studentId;
    /** 1事假 2病假 3其他 */
    private Integer leaveType;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private BigDecimal totalDays;
    private String reason;
    /** 0待审 1通过 2驳回 */
    private Integer status;
    /** 当前待审级别：1班主任 2学工主管 0已结束 */
    private Integer currentLevel;
    private Integer approverEmpId;
    private LocalDateTime approveTime;
    private String approveRemark;
    private LocalDateTime createTime;

    // ===== 展示字段 =====
    private String studentName;
    private String studentNo;
    private Integer clazzId;
    private String clazzName;
    private String currentApproverName;
    private String statusText;
}
