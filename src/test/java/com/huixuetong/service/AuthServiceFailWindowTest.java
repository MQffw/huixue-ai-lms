package com.huixuetong.service;

import com.huixuetong.config.JwtConfig;
import com.huixuetong.exception.AuthException;
import com.huixuetong.mapper.EmpMapper;
import com.huixuetong.mapper.StudentMapper;
import com.huixuetong.pojo.Student;
import com.huixuetong.pojo.dto.LoginRequest;
import com.huixuetong.service.impl.AuthServiceImpl;
import com.huixuetong.utils.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录失败计数的「按时间自动清零」规则
 * <ul>
 *   <li>计数窗口过期（Redis 键消失）→ 计数归零后重新累计</li>
 *   <li>锁定到期 → 计数归零，重新给足次数</li>
 *   <li>窗口内失败满额 → 锁定</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("登录失败计数自动清零")
class AuthServiceFailWindowTest {

    @InjectMocks
    private AuthServiceImpl authService;

    @Mock private StringRedisTemplate redis;
    @Mock private ValueOperations<String, String> valueOps;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtils jwtUtils;
    @Mock private JwtConfig jwtConfig;
    @Mock private EmpMapper empMapper;
    @Mock private StudentMapper studentMapper;

    private static final int STUDENT_ID = 7;
    private static final String STUDENT_NO = "2026200001";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "maxFail", 5);
        ReflectionTestUtils.setField(authService, "lockMinutes", 15);
        ReflectionTestUtils.setField(authService, "failWindowMinutes", 30);

        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("captcha:cid")).thenReturn("abcd");
        when(passwordEncoder.matches(any(), any())).thenReturn(false);
    }

    private LoginRequest request() {
        LoginRequest req = new LoginRequest();
        req.setUsername(STUDENT_NO);
        req.setPassword("wrong-pwd");
        req.setCaptchaId("cid");
        req.setCaptchaCode("abcd");
        return req;
    }

    private void givenStudent(Integer failCount, LocalDateTime lockedUntil) {
        Student s = new Student();
        s.setId(STUDENT_ID);
        s.setNo(STUDENT_NO);
        s.setName("测试学生");
        s.setPassword("$2a$10$abcdefghijklmnopqrstuv");
        s.setStatus(1);
        s.setLoginFailCount(failCount);
        s.setLockedUntil(lockedUntil);
        s.setMustChangePassword(0);
        when(studentMapper.findByNo(STUDENT_NO)).thenReturn(s);
    }

    private AuthException catchLogin() {
        try {
            authService.login(request());
        } catch (AuthException e) {
            return e;
        }
        throw new AssertionError("预期抛出 AuthException");
    }

    @Test
    @DisplayName("计数窗口过期：DB 残留 3 次也重新从 1 次算起")
    void windowExpiredResetsCount() {
        givenStudent(3, null);
        when(redis.hasKey("auth:fail:student:" + STUDENT_ID)).thenReturn(false);
        when(valueOps.increment("auth:fail:student:" + STUDENT_ID)).thenReturn(1L);

        AuthException e = catchLogin();

        assertEquals(AuthException.PASSWORD_WRONG, e.getCode());
        assertTrue(e.getMessage().contains("还可尝试 4 次"), e.getMessage());
        // 先把 DB 残留计数清零，再写入本次的 1 次
        verify(studentMapper).updateLoginState(eq(STUDENT_ID), eq(0), isNull());
        verify(studentMapper).updateLoginState(eq(STUDENT_ID), eq(1), isNull());
    }

    @Test
    @DisplayName("锁定到期：计数归零，不再延续上次的失败次数")
    void expiredLockResetsCount() {
        givenStudent(5, LocalDateTime.now().minusMinutes(1));
        when(valueOps.increment("auth:fail:student:" + STUDENT_ID)).thenReturn(1L);

        AuthException e = catchLogin();

        assertEquals(AuthException.PASSWORD_WRONG, e.getCode());
        assertTrue(e.getMessage().contains("还可尝试 4 次"), e.getMessage());
        verify(studentMapper).updateLoginState(eq(STUDENT_ID), eq(0), isNull());
    }

    @Test
    @DisplayName("窗口内第 5 次失败：锁定，并写入锁定截止时间")
    void lockedAtMaxFail() {
        givenStudent(4, null);
        when(redis.hasKey("auth:fail:student:" + STUDENT_ID)).thenReturn(true);
        when(valueOps.increment("auth:fail:student:" + STUDENT_ID)).thenReturn(5L);

        AuthException e = catchLogin();

        assertEquals(AuthException.ACCOUNT_LOCKED, e.getCode());
        assertTrue(e.getMessage().contains("已锁定 15 分钟"), e.getMessage());
        verify(studentMapper).updateLoginState(eq(STUDENT_ID), eq(5), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("锁定期内：直接拒绝，不再累加失败次数")
    void stillLockedRejects() {
        givenStudent(5, LocalDateTime.now().plusMinutes(10));

        AuthException e = catchLogin();

        assertEquals(AuthException.ACCOUNT_LOCKED, e.getCode());
        verify(valueOps, never()).increment(any());
        verify(studentMapper, never()).updateLoginState(anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("每次失败都刷新滑动窗口 TTL")
    void eachFailRefreshesWindow() {
        givenStudent(1, null);
        when(redis.hasKey("auth:fail:student:" + STUDENT_ID)).thenReturn(true);
        when(valueOps.increment("auth:fail:student:" + STUDENT_ID)).thenReturn(2L);

        catchLogin();

        verify(redis).expire("auth:fail:student:" + STUDENT_ID, java.time.Duration.ofMinutes(30));
    }
}
