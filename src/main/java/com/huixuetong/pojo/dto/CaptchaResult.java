package com.huixuetong.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 图形验证码
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CaptchaResult {
    private String captchaId;
    /** PNG 图片 Base64（不含 data:image/png;base64, 前缀） */
    private String img;
}
