package com.huixuetong.config;

import com.huixuetong.interceptor.RateLimitInterceptor;
import com.huixuetong.interceptor.TokenInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;
import java.util.List;

/**
 * Web配置类 - 注册拦截器和CORS配置
 * <p>
 * CORS 用「来源模式」而不是精确来源：开发时经常用 localhost / 127.0.0.1 / 局域网 IP
 * 混着访问，浏览器发出的 Origin 与白名单差一个字符就会 403 Invalid CORS request。
 * 白名单可通过 {@code hxt.cors.allowed-origins} 覆盖，生产环境应改成真实域名。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    /** 默认放行本机与内网地址（任意端口），仅用于开发 */
    private static final String DEFAULT_ALLOWED_ORIGINS =
            "http://localhost:*,http://127.0.0.1:*,http://192.168.*:*,http://10.*:*,http://172.*:*";

    @Autowired
    private TokenInterceptor tokenInterceptor;

    @Autowired
    private RateLimitInterceptor rateLimitInterceptor;

    @Value("${hxt.cors.allowed-origins:" + DEFAULT_ALLOWED_ORIGINS + "}")
    private String allowedOrigins;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 1. 限流拦截器 - 优先级最高
        //    注册到 /** 是为了让 AI 接口在任何路径下都能被拦住；
        //    但只有 rate-limiter.ai-paths 命中的请求才会被限流，其余业务接口立即放行，不占用令牌。
        registry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/**");

        // 2. 认证拦截器
        registry.addInterceptor(tokenInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                    // 认证公开端点；/auth/password 需要登录态，不能放行
                    "/auth/captcha",
                    "/auth/login",
                    "/auth/refresh",
                    "/auth/logout",
                    "/public/**",
                    "/health",
                    "/swagger-ui/**",
                    "/v3/api-docs/**",
                    "/doc.html",
                    "/webjars/**",
                    "/favicon.ico"
                );
    }

    /**
     * CORS过滤器 - 优先级最高，确保OPTIONS预检请求正常处理
     */
    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilter() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfiguration());

        FilterRegistrationBean<CorsFilter> bean = new FilterRegistrationBean<>(new CorsFilter(source));
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return bean;
    }

    /** 独立的配置方法，便于单测直接校验来源匹配规则 */
    CorsConfiguration corsConfiguration() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> patterns = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        config.setAllowedOriginPatterns(patterns);
        config.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        return config;
    }
}
