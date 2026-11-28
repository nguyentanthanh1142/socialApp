package com.ntt.feed_ai_service.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(
        @DefaultValue("15") long timeoutSeconds,
        @DefaultValue("false") boolean chatEndpointEnabled,
        @DefaultValue("10") int requestsPerMinute,
        @DefaultValue Retry retry) {

    public record Retry(
            @DefaultValue("3") int maxAttempts,
            @DefaultValue("45s") Duration rateLimitDelay,
            @DefaultValue("20s") Duration transientDelay,
            @DefaultValue("2m") Duration visibilityTimeout,
            @DefaultValue("3") int batchSize,
            @DefaultValue("1d") Duration taskTtl) {
    }
}