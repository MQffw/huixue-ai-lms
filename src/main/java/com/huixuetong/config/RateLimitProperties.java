package com.huixuetong.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 限流配置项
 * <p>
 * 对应 application.yml 中的 rate-limiter 节点，全部支持环境变量覆盖：
 * <pre>
 * rate-limiter:
 *   enabled: true                 # 总开关，false 时连 AI 接口也不限流
 *   ai: 10.0                      # AI 接口每秒许可数
 *   ai-paths:                     # 走限流的路径（Ant 风格），只有这些路径会被限流
 *     - /ai/**
 * </pre>
 * 其余业务接口一律不限流。
 */
@Data
@Component
@ConfigurationProperties(prefix = "rate-limiter")
public class RateLimitProperties {

    /** 限流总开关：false 时放行所有请求，仅用于压测/故障排查 */
    private boolean enabled = true;

    /** AI 接口每秒许可数 */
    private double ai = 10.0;

    /** 需要限流的路径（Ant 风格，默认仅 /ai/**，不含 /ai-logs 等普通 CRUD） */
    private List<String> aiPaths = new ArrayList<>(List.of("/ai/**"));
}
