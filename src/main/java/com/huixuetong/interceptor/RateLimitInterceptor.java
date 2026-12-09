package com.huixuetong.interceptor;

import com.google.common.util.concurrent.RateLimiter;
import com.huixuetong.config.RateLimitProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 限流拦截器 - 仅保护 AI 接口，防止大模型调用被高频刷取
 * <p>
 * 只有命中 {@code rate-limiter.ai-paths}（默认 /ai/**）的请求才会经过令牌桶，
 * 其余业务接口一律直接放行，不做任何限流，避免压测/正常业务被限流阈值压制。
 */
@Slf4j
@Component
@Order(1) // 优先级最高，在TokenInterceptor之前执行
public class RateLimitInterceptor implements HandlerInterceptor {

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private final RateLimiter aiRateLimiter;
    private final RateLimitProperties properties;

    public RateLimitInterceptor(@Qualifier("aiRateLimiter") RateLimiter aiRateLimiter,
                                RateLimitProperties properties) {
        this.aiRateLimiter = aiRateLimiter;
        this.properties = properties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 总开关关闭：全部放行
        if (!properties.isEnabled()) {
            return true;
        }

        // 非 AI 接口：不限流，直接放行，不占用令牌
        if (!isAiEndpoint(resolvePath(request))) {
            return true;
        }

        // 尝试获取令牌（非阻塞，立即返回）
        if (aiRateLimiter.tryAcquire()) {
            return true;
        }

        // 限流 - 返回429状态码
        log.warn("接口限流: uri={}, limiter=AI, rate={}/s", request.getRequestURI(), properties.getAi());

        response.setStatus(429);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":429,\"msg\":\"请求过于频繁，请稍后重试\"}");
        return false;
    }

    /**
     * 去掉 context-path，得到用于路径匹配的路径（如 /ai/chat）
     */
    private String resolvePath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) {
            return "";
        }
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }

    /**
     * 判断是否为需要限流的 AI 接口（按 rate-limiter.ai-paths 配置匹配，默认 /ai/**）
     */
    private boolean isAiEndpoint(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        for (String pattern : properties.getAiPaths()) {
            if (PATH_MATCHER.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }
}
