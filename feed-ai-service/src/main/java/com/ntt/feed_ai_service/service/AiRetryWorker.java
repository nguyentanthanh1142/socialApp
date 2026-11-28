package com.ntt.feed_ai_service.service;

import com.ntt.feed_ai_service.configuration.AiProperties;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class AiRetryWorker {

    private static final Logger log = LoggerFactory.getLogger(AiRetryWorker.class);

    private final AiRetryQueueService queue;
    private final PostTaggingService tagging;
    private final GeminiRateLimiter limiter;
    private final AiProperties props;
    private final MeterRegistry metrics;

    public AiRetryWorker(AiRetryQueueService queue, PostTaggingService tagging,
                         GeminiRateLimiter limiter, AiProperties props, MeterRegistry metrics) {
        this.queue = queue;
        this.tagging = tagging;
        this.limiter = limiter;
        this.props = props;
        this.metrics = metrics;
        Gauge.builder("ai.retry.queue.size", queue, AiRetryQueueService::size).register(metrics);
    }

    @Scheduled(fixedDelayString = "${app.ai.retry.poll-interval-ms:5000}")
    public void run() {
        queue.reclaimStale();

        long tokens = limiter.availableTokens();
        if (tokens < 1) {
            return;
        }
        int batch = (int) Math.min(tokens, props.retry().batchSize());

        List<String> ids = queue.claimDue(batch);
        for (String postId : ids) {
            handle(postId);
        }
    }

    private void handle(String postId) {
        var maybeTask = queue.load(postId);
        if (maybeTask.isEmpty()) {
            queue.complete(postId);
            return;
        }
        var task = maybeTask.get();
        int max = props.retry().maxAttempts();
        log.info("Retrying post {} (attempts so far {}/{})", postId, task.attempts(), max);

        try {
            switch (tagging.process(postId, task.content())) {
                case PostTaggingService.Outcome.Done d -> {
                    tagging.save(postId, d.result());
                    queue.complete(postId);
                }
                case PostTaggingService.Outcome.Retry r -> {
                    int attempts = task.attempts() + (r.consumesAttempt() ? 1 : 0);
                    if (attempts >= max) {
                        giveUp(postId, attempts, "exhausted retries: " + r.reason());
                    } else {
                        queue.reschedule(postId, attempts, r.delay());
                    }
                }
                case PostTaggingService.Outcome.Fail f -> {
                    queue.deadLetter(postId, task.attempts() + 1, f.reason());
                    queue.complete(postId);
                }
            }
        } catch (Exception e) {
            log.error("Retry handler error for post {}: {}", postId, e.getMessage());
            int attempts = task.attempts() + 1;
            if (attempts >= max) {
                giveUp(postId, attempts, "handler error: " + e.getMessage());
            } else {
                queue.reschedule(postId, attempts, props.retry().transientDelay());
            }
        }
    }

    private void giveUp(String postId, int attempts, String reason) {
        tagging.saveFallback(postId);
        queue.deadLetter(postId, attempts, reason);
        queue.complete(postId);
        metrics.counter("ai.tagging", "outcome", "exhausted").increment();
    }
}