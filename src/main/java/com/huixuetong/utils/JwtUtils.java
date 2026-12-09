package com.huixuetong.utils;

import com.huixuetong.config.JwtConfig;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;
import java.util.Map;

/**
 * JWT 工具（jjwt 0.12.x）
 * <p>
 * 双 token：
 * <ul>
 *   <li>access：无状态，claims 带 uid / type / role / name，有效期 2h</li>
 *   <li>refresh：claims 带 uid / type / jti，jti 白名单存 Redis，有效期 7d，换发时旋转</li>
 * </ul>
 * 密钥由配置字符串经 SHA-256 派生为 256bit，避免原密钥长度不足导致 HS256 校验失败；
 * 同时保留 JWT_PREVIOUS_SECRET 用于密钥轮换过渡期。
 */
@Component
public class JwtUtils {

    private final JwtConfig jwtConfig;
    private SecretKey currentKey;
    private SecretKey previousKey;


    public JwtUtils(JwtConfig jwtConfig) {
        this.jwtConfig = jwtConfig;
    }

    @PostConstruct
    public void init() {
        this.currentKey = deriveKey(jwtConfig.getSecret());
        String envPrev = System.getenv("JWT_PREVIOUS_SECRET");
        if (envPrev != null && !envPrev.isEmpty()) {
            this.previousKey = deriveKey(envPrev);
        }
    }

    /** 生成 access token */
    public String generateAccessToken(Map<String, Object> claims) {
        return build(claims, jwtConfig.getAccessExpiration());
    }

    /** 生成 refresh token（必须带 jti，用于 Redis 白名单与旋转） */
    public String generateRefreshToken(Map<String, Object> claims) {
        return build(claims, jwtConfig.getRefreshExpiration());
    }

    private String build(Map<String, Object> claims, long ttlMillis) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .claims(claims)
                .issuedAt(new Date(now))
                .expiration(new Date(now + ttlMillis))
                .signWith(currentKey)
                .compact();
    }

    /**
     * 解析并校验签名/有效期
     *
     * @throws io.jsonwebtoken.JwtException 签名错误或已过期
     */
    public Claims parseToken(String token) {
        try {
            return Jwts.parser().verifyWith(currentKey).build()
                    .parseSignedClaims(token).getPayload();
        } catch (Exception e) {
            if (previousKey != null) {
                // 密钥轮换过渡期：旧密钥签发的 token 仍可用
                return Jwts.parser().verifyWith(previousKey).build()
                        .parseSignedClaims(token).getPayload();
            }
            throw e;
        }
    }

    private SecretKey deriveKey(String secret) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8));
            return Keys.hmacShaKeyFor(digest);
        } catch (Exception e) {
            throw new IllegalStateException("JWT 密钥派生失败", e);
        }
    }
}
