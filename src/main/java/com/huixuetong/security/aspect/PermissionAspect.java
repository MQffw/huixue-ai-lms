package com.huixuetong.security.aspect;

import com.huixuetong.exception.AuthException;
import com.huixuetong.exception.ForbiddenException;
import com.huixuetong.security.annotation.RequiresRole;
import com.huixuetong.utils.CurrentHolder;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

/**
 * 权限切面
 * <p>
 * 支持方法级与类级 {@link RequiresRole}：方法注解优先，其次取类注解。
 * 角色不匹配抛 {@link ForbiddenException}，由全局处理器返回 HTTP 403。
 */
@Aspect
@Component
@Slf4j
public class PermissionAspect {

    @Around("@annotation(com.huixuetong.security.annotation.RequiresRole) "
            + "|| @within(com.huixuetong.security.annotation.RequiresRole)")
    public Object checkPermission(ProceedingJoinPoint joinPoint) throws Throwable {
        RequiresRole requiresRole = resolveAnnotation(joinPoint);
        if (requiresRole == null) {
            return joinPoint.proceed();
        }

        Integer uid = CurrentHolder.getId();
        if (uid == null) {
            // 正常情况下 TokenInterceptor 已拦截，这里兜底
            throw new AuthException(AuthException.TOKEN_INVALID, "未登录");
        }

        String role = CurrentHolder.getRole();
        for (String allowed : requiresRole.value()) {
            if (allowed.equalsIgnoreCase(role)) {
                return joinPoint.proceed();
            }
        }

        String desc = requiresRole.description();
        log.warn("越权访问被拒绝: uid={}, role={}, target={}, required={}",
                uid, role, joinPoint.getSignature().toShortString(), String.join("/", requiresRole.value()));
        throw new ForbiddenException(desc.isEmpty() ? "无权限访问该功能" : desc + "（无权限）");
    }

    private RequiresRole resolveAnnotation(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        RequiresRole annotation = signature.getMethod().getAnnotation(RequiresRole.class);
        if (annotation != null) {
            return annotation;
        }
        return joinPoint.getTarget().getClass().getAnnotation(RequiresRole.class);
    }
}
