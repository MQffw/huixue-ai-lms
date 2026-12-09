package com.huixuetong.exception;

/**
 * 越权访问异常：由权限切面抛出，全局处理器转成 HTTP 403
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
