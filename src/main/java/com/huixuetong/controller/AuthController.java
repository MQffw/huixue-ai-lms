package com.huixuetong.controller;

import com.huixuetong.exception.AuthException;
import com.huixuetong.pojo.Result;
import com.huixuetong.pojo.dto.CaptchaResult;
import com.huixuetong.pojo.dto.LoginRequest;
import com.huixuetong.pojo.dto.LoginResult;
import com.huixuetong.security.annotation.RequiresRole;
import com.huixuetong.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 统一认证入口
 * <p>
 * 旧 /login 已下线，避免出现双入口（方案 §7.4）。
 */
@Tag(name = "登录认证", description = "图形验证码 + 工号/学号密码登录，双 token")
@Slf4j
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "获取图形验证码", description = "返回 captchaId 与 PNG 的 Base64，5 分钟有效、一次性")
    @GetMapping("/captcha")
    public Result captcha() {
        CaptchaResult captcha = authService.captcha();
        return Result.success(captcha);
    }

    @Operation(summary = "登录", description = "username 传工号或学号，后端自动识别")
    @PostMapping("/login")
    public Result login(@RequestBody LoginRequest request) {
        try {
            LoginResult result = authService.login(request);
            log.info("登录成功: type={}, id={}", result.getUser().getType(), result.getUser().getId());
            return Result.success(result);
        } catch (AuthException e) {
            log.warn("登录失败: account={}, code={}, reason={}",
                    request.getUsername(), e.getCode(), e.getMessage());
            return Result.error(e.getCode(), e.getMessage());
        }
    }

    @Operation(summary = "刷新令牌", description = "用 refreshToken 换新的一对 token，旧 refreshToken 立即作废")
    @PostMapping("/refresh")
    public Result refresh(@RequestBody Map<String, String> body) {
        try {
            return Result.success(authService.refresh(body.get("refreshToken")));
        } catch (AuthException e) {
            return Result.error(e.getCode(), e.getMessage());
        }
    }

    @Operation(summary = "退出登录", description = "撤销 refreshToken")
    @PostMapping("/logout")
    public Result logout(@RequestBody(required = false) Map<String, String> body) {
        authService.logout(body == null ? null : body.get("refreshToken"));
        return Result.success();
    }

    @Operation(summary = "修改密码", description = "教师/学生通用，按登录身份落到对应表")
    @PutMapping("/password")
    public Result changePassword(@RequestBody Map<String, String> body) {
        String oldPassword = body.get("oldPassword");
        String newPassword = body.get("newPassword");
        if (oldPassword == null || oldPassword.isEmpty()) {
            return Result.error("请输入旧密码");
        }
        if (newPassword == null || newPassword.length() < 6) {
            return Result.error("新密码长度不能少于6位");
        }
        try {
            authService.changePassword(oldPassword, newPassword);
            return Result.success();
        } catch (AuthException e) {
            return Result.error(e.getCode(), e.getMessage());
        }
    }

    @Operation(summary = "强制修改密码", description = "仅「必须改密」状态可用，不校验旧密码")
    @PutMapping("/password/force")
    public Result forceChangePassword(@RequestBody Map<String, String> body) {
        String newPassword = body.get("newPassword");
        if (newPassword == null || newPassword.length() < 6) {
            return Result.error("新密码长度不能少于6位");
        }
        try {
            authService.forceChangePassword(newPassword);
            return Result.success();
        } catch (AuthException e) {
            return Result.error(e.getCode(), e.getMessage());
        }
    }

    @Operation(summary = "重置密码（管理员）", description = "重置为默认密码并强制该账号下次登录改密")
    @RequiresRole(value = {"ADMIN"}, description = "重置密码")
    @PutMapping("/reset-password")
    public Result resetPassword(@RequestBody Map<String, Object> body) {
        Object typeObj = body.get("type");
        Object idObj = body.get("id");
        if (typeObj == null || idObj == null) {
            return Result.error("参数不完整：需要 type 与 id");
        }
        String type = String.valueOf(typeObj);
        if (!"teacher".equalsIgnoreCase(type) && !"student".equalsIgnoreCase(type)) {
            return Result.error("type 只能是 teacher 或 student");
        }
        Integer id;
        try {
            id = Integer.valueOf(String.valueOf(idObj));
        } catch (NumberFormatException e) {
            return Result.error("id 必须是数字");
        }
        try {
            authService.resetPassword(type, id);
            return Result.success();
        } catch (AuthException e) {
            return Result.error(e.getCode(), e.getMessage());
        }
    }
}
