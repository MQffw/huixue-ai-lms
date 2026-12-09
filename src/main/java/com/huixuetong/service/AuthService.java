package com.huixuetong.service;

import com.huixuetong.pojo.dto.CaptchaResult;
import com.huixuetong.pojo.dto.LoginRequest;
import com.huixuetong.pojo.dto.LoginResult;

/**
 * 统一认证服务：图形验证码 + 工号/学号密码登录 + 双 token
 */
public interface AuthService {

    /** 生成图形验证码，答案存 Redis，5 分钟有效、一次性 */
    CaptchaResult captcha();

    /** 登录：先查学号，再查工号 */
    LoginResult login(LoginRequest request);

    /** 用 refresh token 换新的一对 token（旋转） */
    LoginResult refresh(String refreshToken);

    /** 退出登录：撤销 refresh token */
    void logout(String refreshToken);

    /** 修改当前登录用户密码（需校验旧密码） */
    void changePassword(String oldPassword, String newPassword);

    /**
     * 强制修改密码：不校验旧密码，仅当账号处于「必须改密」状态时允许
     */
    void forceChangePassword(String newPassword);

    /**
     * 管理员重置密码为默认密码，并置「下次登录必须改密」
     *
     * @param userType teacher / student
     */
    void resetPassword(String userType, Integer id);
}
