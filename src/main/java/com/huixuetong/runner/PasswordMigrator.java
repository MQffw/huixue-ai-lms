package com.huixuetong.runner;

import com.huixuetong.mapper.EmpMapper;
import com.huixuetong.mapper.StudentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 存量密码一次性迁移（方案 §3.4）
 * <p>
 * 启动时扫描 emp / student：
 * <ul>
 *   <li>已是 BCrypt 密文的跳过（幂等，可重复启动）</li>
 *   <li>明文密码 → 原值重哈希，保证老账号还能用原密码登录</li>
 *   <li>密码为空（学生初始无密码）→ 统一设为 123456 的密文</li>
 * </ul>
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class PasswordMigrator implements CommandLineRunner {

    private static final String BCRYPT_PREFIX_2A = "$2a$";
    private static final String BCRYPT_PREFIX_2B = "$2b$";
    private static final String BCRYPT_PREFIX_2Y = "$2y$";

    private final EmpMapper empMapper;
    private final StudentMapper studentMapper;
    private final PasswordEncoder passwordEncoder;

    @Value("${hxt.password.default:123456}")
    private String defaultPassword;

    @Override
    public void run(String... args) {
        try {
            // 先计数：绝大多数启动都没有待迁移账号，避免全表读取密码并打印到日志
            long empPending = empMapper.countPasswordsToMigrate();
            long stuPending = studentMapper.countPasswordsToMigrate();
            if (empPending == 0 && stuPending == 0) {
                log.info("密码迁移检查完成：所有账号已是 BCrypt 密文，无需处理");
                return;
            }

            int empFixed = migrate(empMapper.findAllPasswords(), true);
            int stuFixed = migrate(studentMapper.findAllPasswords(), false);
            if (empFixed + stuFixed > 0) {
                log.info("密码迁移完成：emp 更新 {} 条，student 更新 {} 条（默认密码 {}）",
                        empFixed, stuFixed, defaultPassword);
            } else {
                log.info("密码迁移检查完成：所有账号已是 BCrypt 密文，无需处理");
            }
        } catch (Exception e) {
            // 迁移失败不阻断启动，登录时还有明文兜底升级逻辑
            log.error("密码迁移失败，请检查数据库连接", e);
        }
    }

    private int migrate(List<Map<String, Object>> rows, boolean isEmp) {
        int fixed = 0;
        for (Map<String, Object> row : rows) {
            Integer id = ((Number) row.get("id")).intValue();
            String account = String.valueOf(row.get("account"));
            Object pwdObj = row.get("password");
            String stored = pwdObj == null ? null : pwdObj.toString();

            if (isBcrypt(stored)) {
                continue;
            }
            boolean emptyPassword = (stored == null || stored.isBlank());
            String raw = emptyPassword ? defaultPassword : stored;
            String hash = passwordEncoder.encode(raw);
            if (emptyPassword) {
                // 系统代设的初始密码 → 下次登录必须修改
                if (isEmp) {
                    empMapper.resetPassword(id, hash);
                } else {
                    studentMapper.resetPassword(id, hash);
                }
            } else if (isEmp) {
                empMapper.updatePassword(id, hash);
            } else {
                studentMapper.updatePassword(id, hash);
            }
            fixed++;
            log.debug("密码已加密: {}={}", isEmp ? "emp" : "student", account);
        }
        return fixed;
    }

    private boolean isBcrypt(String stored) {
        return stored != null && (stored.startsWith(BCRYPT_PREFIX_2A)
                || stored.startsWith(BCRYPT_PREFIX_2B)
                || stored.startsWith(BCRYPT_PREFIX_2Y));
    }
}
