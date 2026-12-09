package com.huixuetong.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 登录/刷新结果：双 token + 用户信息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginResult {
    private String accessToken;
    private String refreshToken;
    /** access token 有效期（秒） */
    private Long expiresIn;
    private LoginUser user;
}
