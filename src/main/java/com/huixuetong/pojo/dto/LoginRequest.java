package com.huixuetong.pojo.dto;

import lombok.Data;

/**
 * 登录请求：学号/工号 + 密码 + 图形验证码
 */
@Data
public class LoginRequest {
    /** 工号（emp.username）或学号（student.no），后端自动识别 */
    private String username;
    private String password;
    private String captchaId;
    private String captchaCode;
}
