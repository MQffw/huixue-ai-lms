package com.huixuetong.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/**
 * JWT 配置
 * <p>
 * access token 2h（无状态，不落库）；refresh token 7d（Redis 存 jti 白名单，支持旋转与撤销）。
 */
@Configuration
public class JwtConfig {

    @Value("${jwt.secret}")
    private String secret;

    /** access token 有效期，默认 2 小时 */
    @Value("${jwt.access-expiration:7200000}")
    private long accessExpiration;

    /** refresh token 有效期，默认 7 天 */
    @Value("${jwt.refresh-expiration:604800000}")
    private long refreshExpiration;

    public String getSecret() { return secret; }
    public long getAccessExpiration() { return accessExpiration; }
    public long getRefreshExpiration() { return refreshExpiration; }

    /** access 有效期（秒），供签发 JWT 与返回给前端使用 */
    public long getAccessExpiresInSeconds() { return accessExpiration / 1000; }
}
