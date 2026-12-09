package com.huixuetong.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * CORS 来源匹配：开发时 localhost / 127.0.0.1 / 局域网 IP 混用不能被拦，
 * 外部域名仍然要拒绝。
 */
@DisplayName("CORS 来源白名单")
class WebConfigCorsTest {

    private WebConfig webConfig() {
        WebConfig config = new WebConfig();
        ReflectionTestUtils.setField(config, "allowedOrigins",
                "http://localhost:*,http://127.0.0.1:*,http://192.168.*:*,http://10.*:*,http://172.*:*");
        return config;
    }

    @Test
    @DisplayName("本机三种写法都放行")
    void allowsLocalOrigins() {
        CorsConfiguration cors = webConfig().corsConfiguration();
        assertEquals("http://localhost:5173", cors.checkOrigin("http://localhost:5173"));
        assertEquals("http://127.0.0.1:5173", cors.checkOrigin("http://127.0.0.1:5173"));
        assertEquals("http://127.0.0.1:4173", cors.checkOrigin("http://127.0.0.1:4173"));
    }

    @Test
    @DisplayName("局域网 IP 放行")
    void allowsLanOrigins() {
        CorsConfiguration cors = webConfig().corsConfiguration();
        assertEquals("http://192.168.10.116:5173", cors.checkOrigin("http://192.168.10.116:5173"));
        assertEquals("http://10.190.129.240:5173", cors.checkOrigin("http://10.190.129.240:5173"));
        assertEquals("http://172.24.160.1:5173", cors.checkOrigin("http://172.24.160.1:5173"));
    }

    @Test
    @DisplayName("外部域名仍然拒绝")
    void rejectsExternalOrigin() {
        CorsConfiguration cors = webConfig().corsConfiguration();
        assertNull(cors.checkOrigin("http://evil.example.com"));
        assertNull(cors.checkOrigin("https://huixuetong.example.com"));
    }
}
