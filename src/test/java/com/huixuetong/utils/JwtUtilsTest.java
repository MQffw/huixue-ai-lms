package com.huixuetong.utils;

import com.huixuetong.config.JwtConfig;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 双 token 签发与校验
 */
@DisplayName("JWT 双 token")
class JwtUtilsTest {

    private JwtUtils jwtUtils;

    @BeforeEach
    void setUp() {
        JwtConfig config = new JwtConfig();
        ReflectionTestUtils.setField(config, "secret", "unit-test-secret-for-huixuetong-jwt");
        ReflectionTestUtils.setField(config, "accessExpiration", 7200000L);
        ReflectionTestUtils.setField(config, "refreshExpiration", 604800000L);

        jwtUtils = new JwtUtils(config);
        jwtUtils.init();
    }

    @Test
    @DisplayName("access token 往返：claims 不丢失")
    void accessTokenRoundTrip() {
        Map<String, Object> claims = new HashMap<>();
        claims.put("uid", 7);
        claims.put("type", "teacher");
        claims.put("role", "ADMIN");
        claims.put("name", "施耐庵");
        claims.put("username", "shinaian");

        String token = jwtUtils.generateAccessToken(claims);
        Claims parsed = jwtUtils.parseToken(token);

        assertEquals(7, ((Number) parsed.get("uid")).intValue());
        assertEquals("teacher", parsed.get("type"));
        assertEquals("ADMIN", parsed.get("role"));
        assertEquals("shinaian", parsed.get("username"));
        assertNotNull(parsed.getExpiration());
    }

    @Test
    @DisplayName("refresh token 携带 jti")
    void refreshTokenHasJti() {
        Map<String, Object> claims = new HashMap<>();
        claims.put("uid", 1);
        claims.put("type", "student");
        claims.put("jti", "abc123");

        Claims parsed = jwtUtils.parseToken(jwtUtils.generateRefreshToken(claims));

        assertEquals("abc123", parsed.get("jti"));
        assertEquals("student", parsed.get("type"));
        // refresh 有效期应长于 access
        assertTrue(parsed.getExpiration().getTime() - System.currentTimeMillis() > 6L * 24 * 3600 * 1000);
    }

    @Test
    @DisplayName("被篡改的 token 解析失败")
    void tamperedTokenRejected() {
        Map<String, Object> claims = new HashMap<>();
        claims.put("uid", 1);
        String token = jwtUtils.generateAccessToken(claims);
        String tampered = token.substring(0, token.length() - 3) + "xyz";

        assertThrows(Exception.class, () -> jwtUtils.parseToken(tampered));
    }
}
