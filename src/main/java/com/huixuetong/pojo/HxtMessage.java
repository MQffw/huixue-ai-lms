package com.huixuetong.pojo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内信（hxt_message）
 */
@Data
public class HxtMessage {
    private Integer id;
    private Integer receiverId;
    /** 1教师 2学生 */
    private Integer receiverType;
    private String title;
    private String content;
    private Integer isRead;
    private LocalDateTime createTime;
}
