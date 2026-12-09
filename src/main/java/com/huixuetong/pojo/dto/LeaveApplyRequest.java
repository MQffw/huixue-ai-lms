package com.huixuetong.pojo.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学生请假申请入参
 */
@Data
public class LeaveApplyRequest {
    /** 1事假 2病假 3其他 */
    private Integer leaveType;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String reason;
}
