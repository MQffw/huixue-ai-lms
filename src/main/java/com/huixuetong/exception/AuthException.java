package com.huixuetong.exception;

/**
 * 认证异常：携带业务码，便于前端区分「验证码错 / 账号不存在 / 密码错 / 锁定 / 禁用」
 */
public class AuthException extends RuntimeException {

    public static final int CAPTCHA_INVALID = 4001;
    public static final int ACCOUNT_NOT_FOUND = 4002;
    public static final int PASSWORD_WRONG = 4003;
    public static final int ACCOUNT_LOCKED = 4004;
    public static final int ACCOUNT_DISABLED = 4005;
    public static final int TOKEN_INVALID = 4006;

    private final int code;

    public AuthException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
