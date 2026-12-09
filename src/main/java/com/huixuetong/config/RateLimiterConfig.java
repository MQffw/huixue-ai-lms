package com.huixuetong.config;

import com.google.common.util.concurrent.RateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 限流配置 - 使用 Guava RateLimiter
 * <p>
 * 仅对 AI 接口（{@code rate-limiter.ai-paths}）限流，普通业务接口不限流。
 * <p>
 * 注意：Guava RateLimiter 是「单机」限流器，每个 JVM 实例各自持有一个令牌桶。
 * 多节点部署时实际放行速率 = 单机速率 × 节点数（例如 2 节点、ai=10/s，
 * 全局就是约 20/s）。如需全局精确限流，应换成 Redis + Lua 的集中式方案。
 */
@Configuration
public class RateLimiterConfig {

    private final RateLimitProperties properties;

    public RateLimiterConfig(RateLimitProperties properties) {
        this.properties = properties;
    }

    /**
     * AI 接口限流器（默认 10 次/秒）
     */
    @Bean("aiRateLimiter")
    public RateLimiter aiRateLimiter() {
        return RateLimiter.create(properties.getAi());
    }
}
