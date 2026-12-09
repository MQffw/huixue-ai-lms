package com.huixuetong.interceptor;

import com.huixuetong.utils.CurrentHolder;
import com.huixuetong.utils.JwtUtils;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 令牌校验拦截器
 * <p>
 * access token 无状态校验（2h），过期后由前端拿 refresh token 调 /auth/refresh 换新，
 * 服务端不再对 access token 做自动续期。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TokenInterceptor implements HandlerInterceptor {

    private static final String HEADER_TOKEN = "token";
    private static final String HEADER_AUTH = "Authorization";
    private static final String BEARER = "Bearer ";

    /** 需要放行的认证端点；/auth/password 必须携带 token */
    private static final java.util.Set<String> PUBLIC_AUTH_PATHS = java.util.Set.of(
            "/auth/captcha", "/auth/login", "/auth/refresh", "/auth/logout");

    private final JwtUtils jwtUtils;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String requestURI = request.getRequestURI();

        // 1. 放行公开路径（验证码/登录/刷新/退出、健康检查、接口文档）
        if (isPublicPath(requestURI)) {
            return true;
        }

        // 2. 取 token：兼容前端现有的 token 头与标准 Authorization: Bearer
        String token = resolveToken(request);
        if (token == null || token.isEmpty()) {
            writeUnauthorized(response, "未登录");
            return false;
        }

        // 3. 校验并写上下文
        try {
            Claims claims = jwtUtils.parseToken(token);
            Object uid = claims.get("uid");
            CurrentHolder.setId(uid instanceof Number n ? n.intValue() : Integer.valueOf(String.valueOf(uid)));
            CurrentHolder.setUsername(claims.get("username", String.class));
            CurrentHolder.setRole(claims.get("role", String.class));
            CurrentHolder.setUserType(claims.get("type", String.class));
            CurrentHolder.setName(claims.get("name", String.class));
            return true;
        } catch (Exception e) {
            log.warn("令牌校验失败: uri={}, reason={}", requestURI, e.getMessage());
            writeUnauthorized(response, "令牌无效或已过期");
            return false;
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        // 强制清理 ThreadLocal，防止线程复用导致身份串号
        CurrentHolder.remove();
    }

    private String resolveToken(HttpServletRequest request) {
        String token = request.getHeader(HEADER_TOKEN);
        if (token != null && !token.isEmpty()) {
            return token;
        }
        String auth = request.getHeader(HEADER_AUTH);
        if (auth != null && auth.startsWith(BEARER)) {
            return auth.substring(BEARER.length()).trim();
        }
        return null;
    }

    private void writeUnauthorized(HttpServletResponse response, String msg) throws Exception {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":401,\"msg\":\"" + msg + "\"}");
    }

    /**
     * 公开路径：认证相关接口 + 健康检查 + 接口文档
     */
    private boolean isPublicPath(String uri) {
        return PUBLIC_AUTH_PATHS.contains(uri)
            || uri.startsWith("/public/")
            || uri.equals("/health")
            || uri.startsWith("/actuator")
            || uri.startsWith("/swagger")
            || uri.startsWith("/v3/api-docs")
            || uri.startsWith("/doc.html")
            || uri.startsWith("/webjars")
            || uri.startsWith("/favicon");
    }
}
