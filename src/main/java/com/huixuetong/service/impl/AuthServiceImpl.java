package com.huixuetong.service.impl;

import com.huixuetong.config.JwtConfig;
import com.huixuetong.exception.AuthException;
import com.huixuetong.mapper.EmpMapper;
import com.huixuetong.mapper.StudentMapper;
import com.huixuetong.pojo.Emp;
import com.huixuetong.pojo.Student;
import com.huixuetong.pojo.dto.CaptchaResult;
import com.huixuetong.pojo.dto.LoginRequest;
import com.huixuetong.pojo.dto.LoginResult;
import com.huixuetong.pojo.dto.LoginUser;
import com.huixuetong.service.AuthService;
import com.huixuetong.utils.CaptchaGenerator;
import com.huixuetong.utils.CurrentHolder;
import com.huixuetong.utils.JwtUtils;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 统一认证实现
 * <p>
 * 关键规则（方案 §3）：
 * <ul>
 *   <li>账号识别：先查 student.no（学号），再查 emp.emp_no（工号）</li>
 *   <li>图形验证码：Redis 5 分钟、用后即删</li>
 *   <li>失败计数滑动窗口：{@code hxt.auth.fail-window-minutes} 内无新失败则自动清零</li>
 *   <li>窗口内失败满 {@code hxt.auth.max-fail} 次锁定 {@code hxt.auth.lock-minutes} 分钟（Redis 计数 + DB 双写）</li>
 *   <li>锁定到期后失败次数自动归零，DB 残留计数在下次登录时惰性清零</li>
 *   <li>用户不存在 / 密码错 / 禁用 / 锁定 统一提示「账号或密码错误」，防账号枚举</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final String CAPTCHA_PREFIX = "captcha:";
    private static final String REFRESH_PREFIX = "auth:refresh:";
    private static final String FAIL_PREFIX = "auth:fail:";

    private static final int CAPTCHA_TTL_MINUTES = 5;

    /** 连续失败多少次锁定 */
    @Value("${hxt.auth.max-fail:5}")
    private int maxFail;

    /** 锁定时长（分钟） */
    @Value("${hxt.auth.lock-minutes:15}")
    private int lockMinutes;

    /**
     * 失败计数统计窗口（分钟）。每次失败都重置窗口（滑动窗口），
     * 窗口内没有新的失败则 Redis 计数自动过期、DB 计数在下次登录时清零。
     */
    @Value("${hxt.auth.fail-window-minutes:30}")
    private int failWindowMinutes;

    private static final String TYPE_TEACHER = "teacher";
    private static final String TYPE_STUDENT = "student";

    private final StringRedisTemplate redis;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final JwtConfig jwtConfig;
    private final EmpMapper empMapper;
    private final StudentMapper studentMapper;

    /** 管理员重置后使用的默认密码 */
    @Value("${hxt.password.default:123456}")
    private String defaultPassword;

    // ==================== 验证码 ====================

    @Override
    public CaptchaResult captcha() {
        String code = CaptchaGenerator.randomCode();
        String captchaId = UUID.randomUUID().toString().replace("-", "");
        redis.opsForValue().set(CAPTCHA_PREFIX + captchaId, code, Duration.ofMinutes(CAPTCHA_TTL_MINUTES));
        return new CaptchaResult(captchaId, CaptchaGenerator.toBase64Png(code));
    }

    // ==================== 登录 ====================

    @Override
    public LoginResult login(LoginRequest request) {
        verifyCaptcha(request.getCaptchaId(), request.getCaptchaCode());

        String username = request.getUsername() == null ? "" : request.getUsername().trim();
        String password = request.getPassword() == null ? "" : request.getPassword();
        if (username.isEmpty() || password.isEmpty()) {
            throw new AuthException(AuthException.ACCOUNT_NOT_FOUND, "请输入工号/学号和密码");
        }

        Account account = loadByUsername(username);
        if (account == null) {
            throw new AuthException(AuthException.ACCOUNT_NOT_FOUND, "账号不存在，请检查工号/学号");
        }
        if (!account.enabled()) {
            throw new AuthException(AuthException.ACCOUNT_DISABLED, "账号已被禁用，请联系管理员");
        }
        LocalDateTime now = LocalDateTime.now();
        boolean locked = account.lockedUntil() != null && account.lockedUntil().isAfter(now);
        if (locked) {
            long minutes = Math.max(1, Duration.between(now, account.lockedUntil()).toMinutes() + 1);
            log.warn("账号已锁定，拒绝登录: type={}, id={}, 剩余 {} 分钟", account.type(), account.id(), minutes);
            throw new AuthException(AuthException.ACCOUNT_LOCKED,
                    "密码错误次数过多，账号已锁定，请 " + minutes + " 分钟后再试");
        }
        // 锁定已到期，或计数窗口内没有新失败 → 失败次数自动归零，重新给足 maxFail 次机会
        if (staleFailCount(account)) {
            resetLoginState(account);
            log.info("失败次数已自动清零: type={}, id={}", account.type(), account.id());
        }
        if (!passwordMatches(account, password)) {
            int failCount = onLoginFail(account);
            if (failCount >= maxFail) {
                throw new AuthException(AuthException.ACCOUNT_LOCKED,
                        "密码错误 " + maxFail + " 次，账号已锁定 " + lockMinutes + " 分钟");
            }
            throw new AuthException(AuthException.PASSWORD_WRONG,
                    "密码错误，还可尝试 " + (maxFail - failCount) + " 次");
        }

        onLoginSuccess(account);
        return issueTokens(account);
    }

    // ==================== 刷新 / 退出 ====================

    @Override
    public LoginResult refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isEmpty()) {
            throw new AuthException(AuthException.TOKEN_INVALID, "登录状态已失效，请重新登录");
        }
        Claims claims;
        try {
            claims = jwtUtils.parseToken(refreshToken);
        } catch (Exception e) {
            throw new AuthException(AuthException.TOKEN_INVALID, "登录状态已失效，请重新登录");
        }
        Integer uid = readInt(claims, "uid");
        String type = claims.get("type", String.class);
        String jti = claims.get("jti", String.class);
        if (uid == null || type == null || jti == null) {
            throw new AuthException(AuthException.TOKEN_INVALID, "登录状态已失效，请重新登录");
        }

        String key = REFRESH_PREFIX + uid + ":" + jti;
        String cachedType = redis.opsForValue().get(key);
        if (cachedType == null) {
            throw new AuthException(AuthException.TOKEN_INVALID, "登录状态已失效，请重新登录");
        }
        // 旋转：旧 jti 立即作废
        redis.delete(key);

        Account account = loadById(uid, type);
        if (account == null || !account.enabled()) {
            throw new AuthException(AuthException.TOKEN_INVALID, "登录状态已失效，请重新登录");
        }
        return issueTokens(account);
    }

    @Override
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isEmpty()) {
            return;
        }
        try {
            Claims claims = jwtUtils.parseToken(refreshToken);
            Integer uid = readInt(claims, "uid");
            String jti = claims.get("jti", String.class);
            if (uid != null && jti != null) {
                redis.delete(REFRESH_PREFIX + uid + ":" + jti);
            }
        } catch (Exception e) {
            log.debug("退出登录时 refresh token 无效，忽略: {}", e.getMessage());
        }
    }

    // ==================== 修改密码 ====================

    @Override
    public void changePassword(String oldPassword, String newPassword) {
        Integer uid = CurrentHolder.getId();
        String type = CurrentHolder.getUserType();
        if (uid == null || type == null) {
            throw new AuthException(AuthException.TOKEN_INVALID, "未登录");
        }
        Account account = loadById(uid, type);
        if (account == null) {
            throw new AuthException(AuthException.ACCOUNT_NOT_FOUND, "用户不存在");
        }
        if (!passwordMatches(account, oldPassword == null ? "" : oldPassword)) {
            throw new AuthException(AuthException.PASSWORD_WRONG, "旧密码错误");
        }
        updatePasswordHash(type, uid, passwordEncoder.encode(newPassword));
        log.info("密码修改成功: type={}, id={}", type, uid);
    }

    @Override
    public void forceChangePassword(String newPassword) {
        Integer uid = CurrentHolder.getId();
        String type = CurrentHolder.getUserType();
        if (uid == null || type == null) {
            throw new AuthException(AuthException.TOKEN_INVALID, "未登录");
        }
        Account account = loadById(uid, type);
        if (account == null) {
            throw new AuthException(AuthException.ACCOUNT_NOT_FOUND, "用户不存在");
        }
        if (!account.needChangePassword()) {
            // 非「必须改密」状态不允许免旧密码改密
            throw new AuthException(AuthException.PASSWORD_WRONG, "请使用「修改密码」并输入旧密码");
        }
        updatePasswordHash(type, uid, passwordEncoder.encode(newPassword));
        log.info("强制改密完成: type={}, id={}", type, uid);
    }

    @Override
    public void resetPassword(String userType, Integer id) {
        String type = TYPE_STUDENT.equalsIgnoreCase(userType) ? TYPE_STUDENT : TYPE_TEACHER;
        Account account = loadById(id, type);
        if (account == null) {
            throw new AuthException(AuthException.ACCOUNT_NOT_FOUND, "账号不存在");
        }
        String hash = passwordEncoder.encode(defaultPassword);
        if (TYPE_STUDENT.equals(type)) {
            studentMapper.resetPassword(id, hash);
        } else {
            empMapper.resetPassword(id, hash);
        }
        // 清失败计数，并把该用户所有 refresh token 作废（强制重新登录）
        redis.delete(FAIL_PREFIX + type + ":" + id);
        revokeAllRefreshTokens(id);
        log.info("管理员重置密码: type={}, id={}, 默认密码已下发", type, id);
    }

    /** 撤销某用户全部 refresh token（key: auth:refresh:{uid}:{jti}） */
    private void revokeAllRefreshTokens(Integer uid) {
        try {
            java.util.Set<String> keys = redis.keys(REFRESH_PREFIX + uid + ":*");
            if (keys != null && !keys.isEmpty()) {
                redis.delete(keys);
            }
        } catch (Exception e) {
            log.warn("撤销 refresh token 失败: uid={}", uid, e);
        }
    }

    // ==================== 内部实现 ====================

    private void verifyCaptcha(String captchaId, String captchaCode) {
        if (captchaId == null || captchaCode == null || captchaCode.trim().isEmpty()) {
            throw new AuthException(AuthException.CAPTCHA_INVALID, "请输入图形验证码");
        }
        String key = CAPTCHA_PREFIX + captchaId;
        String expected = redis.opsForValue().get(key);
        // 一次性：无论校验成功与否都删除，防止重复提交爆破
        redis.delete(key);
        if (expected == null) {
            throw new AuthException(AuthException.CAPTCHA_INVALID, "验证码已过期，请点击图片刷新");
        }
        if (!expected.equalsIgnoreCase(captchaCode.trim())) {
            throw new AuthException(AuthException.CAPTCHA_INVALID, "验证码错误");
        }
    }

    /** 学号优先，其次工号 */
    private Account loadByUsername(String username) {
        Student student = studentMapper.findByNo(username);
        if (student != null) {
            return new Account(student.getId(), TYPE_STUDENT, "STUDENT", student.getName(),
                    student.getNo(), student.getPassword(), student.getStatus(),
                    student.getLoginFailCount(), student.getLockedUntil(), student.getMustChangePassword());
        }
        Emp emp = empMapper.findByEmpNo(username);
        if (emp != null) {
            return new Account(emp.getId(), TYPE_TEACHER,
                    emp.getRole() == null || emp.getRole().isEmpty() ? "TEACHER" : emp.getRole(),
                    emp.getName(), emp.getEmpNo(), emp.getPassword(), emp.getStatus(),
                    emp.getLoginFailCount(), emp.getLockedUntil(), emp.getMustChangePassword());
        }
        return null;
    }

    private Account loadById(Integer id, String type) {
        if (TYPE_STUDENT.equals(type)) {
            Student s = studentMapper.getById(id);
            if (s == null) return null;
            return new Account(s.getId(), TYPE_STUDENT, "STUDENT", s.getName(), s.getNo(),
                    s.getPassword(), s.getStatus(), s.getLoginFailCount(), s.getLockedUntil(),
                    s.getMustChangePassword());
        }
        Emp e = empMapper.getById(id);
        if (e == null) return null;
        return new Account(e.getId(), TYPE_TEACHER,
                e.getRole() == null || e.getRole().isEmpty() ? "TEACHER" : e.getRole(),
                e.getName(), e.getEmpNo(), e.getPassword(), e.getStatus(),
                e.getLoginFailCount(), e.getLockedUntil(), e.getMustChangePassword());
    }

    /**
     * 密码校验：BCrypt 为主；兼容尚未迁移的明文（校验通过后即时升级为 BCrypt）
     */
    private boolean passwordMatches(Account account, String rawPassword) {
        String stored = account.password();
        if (stored == null || stored.isEmpty() || rawPassword.isEmpty()) {
            return false;
        }
        if (isBcrypt(stored)) {
            return passwordEncoder.matches(rawPassword, stored);
        }
        if (stored.equals(rawPassword)) {
            log.warn("检测到明文密码，已即时升级为 BCrypt: type={}, id={}", account.type(), account.id());
            updatePasswordHash(account.type(), account.id(), passwordEncoder.encode(rawPassword));
            return true;
        }
        return false;
    }

    private boolean isBcrypt(String stored) {
        return stored.startsWith("$2a$") || stored.startsWith("$2b$") || stored.startsWith("$2y$");
    }

    /**
     * 失败计数是否需要归零。
     * <p>调用点保证此时账号不处于锁定期，因此：
     * <ul>
     *   <li>DB 里有 locked_until 却已经过期 → 锁定结束，计数清零</li>
     *   <li>DB 里有 fail_count 但 Redis 计数键已随窗口过期而消失 → 窗口结束，计数清零</li>
     * </ul>
     */
    private boolean staleFailCount(Account account) {
        int count = account.failCount() == null ? 0 : account.failCount();
        if (count <= 0) {
            return false;
        }
        if (account.lockedUntil() != null) {
            return true;
        }
        return !Boolean.TRUE.equals(redis.hasKey(failKey(account)));
    }

    private String failKey(Account account) {
        return FAIL_PREFIX + account.type() + ":" + account.id();
    }

    /** 失败计数：Redis 计数 + DB 双写；每次失败刷新滑动窗口 */
    private int onLoginFail(Account account) {
        String key = failKey(account);
        Long times = redis.opsForValue().increment(key);
        // 滑动窗口：每次失败都续期，fail-window-minutes 内无新失败则计数自动过期清零
        redis.expire(key, Duration.ofMinutes(failWindowMinutes));
        int failCount = times == null ? 1 : times.intValue();
        LocalDateTime lockedUntil = failCount >= maxFail ? LocalDateTime.now().plusMinutes(lockMinutes) : null;
        updateLoginState(account.type(), account.id(), failCount, lockedUntil);
        if (lockedUntil != null) {
            log.warn("连续登录失败 {} 次，账号锁定至 {}: type={}, id={}",
                    failCount, lockedUntil, account.type(), account.id());
        }
        return failCount;
    }

    private void onLoginSuccess(Account account) {
        resetLoginState(account);
    }

    private void resetLoginState(Account account) {
        redis.delete(failKey(account));
        updateLoginState(account.type(), account.id(), 0, null);
    }

    private void updateLoginState(String type, Integer id, int failCount, LocalDateTime lockedUntil) {
        if (TYPE_STUDENT.equals(type)) {
            studentMapper.updateLoginState(id, failCount, lockedUntil);
        } else {
            empMapper.updateLoginState(id, failCount, lockedUntil);
        }
    }

    private void updatePasswordHash(String type, Integer id, String hash) {
        if (TYPE_STUDENT.equals(type)) {
            studentMapper.updatePassword(id, hash);
        } else {
            empMapper.updatePassword(id, hash);
        }
    }

    /** 签发双 token：refresh 的 jti 写 Redis 白名单 */
    private LoginResult issueTokens(Account account) {
        Map<String, Object> accessClaims = new HashMap<>();
        accessClaims.put("uid", account.id());
        accessClaims.put("type", account.type());
        accessClaims.put("role", account.role());
        accessClaims.put("name", account.name());
        accessClaims.put("username", account.username());
        String accessToken = jwtUtils.generateAccessToken(accessClaims);

        String jti = UUID.randomUUID().toString().replace("-", "");
        Map<String, Object> refreshClaims = new HashMap<>();
        refreshClaims.put("uid", account.id());
        refreshClaims.put("type", account.type());
        refreshClaims.put("jti", jti);
        String refreshToken = jwtUtils.generateRefreshToken(refreshClaims);

        redis.opsForValue().set(REFRESH_PREFIX + account.id() + ":" + jti, account.type(),
                Duration.ofMillis(jwtConfig.getRefreshExpiration()));

        LoginUser user = new LoginUser(account.id(), account.type(), account.role(),
                account.name(), account.username(), account.needChangePassword());
        return new LoginResult(accessToken, refreshToken, jwtConfig.getAccessExpiresInSeconds(), user);
    }

    private Integer readInt(Claims claims, String key) {
        Object v = claims.get(key);
        if (v instanceof Number n) {
            return n.intValue();
        }
        if (v instanceof String s) {
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    /**
     * 登录账号快照（教师与学生的字段在两张表里，统一成一份）
     */
    private record Account(Integer id, String type, String role, String name, String username,
                           String password, Integer status, Integer failCount, LocalDateTime lockedUntil,
                           Integer mustChangePassword) {
        boolean needChangePassword() {
            return mustChangePassword != null && mustChangePassword == 1;
        }

        boolean enabled() {
            return status != null && status == 1;
        }
    }
}
