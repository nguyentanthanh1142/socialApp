package com.ntt.feed_ai_service.service;

import com.ntt.feed_ai_service.configuration.AiProperties;
import com.ntt.feed_ai_service.configuration.RateLimitConfig;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class GeminiRateLimiter {

    private static final String BUCKET_KEY = "gemini-global-rate-limit";
    private static final String COOLDOWN_KEY = "ai:gemini:cooldown";
    private static final Duration BUCKET_EMPTY_DELAY = Duration.ofSeconds(10);

    private final ProxyManager<String> proxyManager;
    private final StringRedisTemplate redis;
    private final AiProperties props;

    public GeminiRateLimiter(ProxyManager<String> proxyManager, StringRedisTemplate redis, AiProperties props) {
        this.proxyManager = proxyManager;
        this.redis = redis;
        this.props = props;
    }

    private Bucket bucket() {
        return proxyManager.builder().build(BUCKET_KEY,
                RateLimitConfig.createQuotaConfig(props.requestsPerMinute()));
    }

    public boolean tryAcquire() {
        return !inCooldown() && bucket().tryConsume(1);
    }

    public long availableTokens() {
        return inCooldown() ? 0 : bucket().getAvailableTokens();
    }

    public void startCooldown(Duration duration) {
        redis.opsForValue().set(COOLDOWN_KEY, "1", duration);
    }

    public boolean inCooldown() {
        return Boolean.TRUE.equals(redis.hasKey(COOLDOWN_KEY));
    }

    public Duration retryAfter() {
        Long ttl = redis.getExpire(COOLDOWN_KEY);
        if (ttl != null && ttl > 0) {
            return Duration.ofSeconds(ttl + 1);
        }
        return BUCKET_EMPTY_DELAY;
    }
}