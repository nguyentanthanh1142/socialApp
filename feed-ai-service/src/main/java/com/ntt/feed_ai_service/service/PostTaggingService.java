package com.ntt.feed_ai_service.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.feed_ai_service.configuration.AiProperties;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PostTaggingService {

    private static final Logger log = LoggerFactory.getLogger(PostTaggingService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern RETRY_IN = Pattern.compile("retry in ([0-9]+(?:\\.[0-9]+)?)s", Pattern.CASE_INSENSITIVE);

    static final String AI_KEY_PREFIX = "post:ai:";
    static final Duration AI_TTL = Duration.ofDays(30);
    static final int MAX_CONTENT_CHARS = 1000;
    static final int MAX_TOPICS = 3;
    static final Set<String> ALLOWED_TOPICS = Set.of(
            "tech", "travel", "food", "sport", "music", "movies", "fashion", "health",
            "education", "business", "gaming", "pets", "family", "life", "news", "other");

    private static final String SYSTEM_PROMPT = """
            You classify social media posts. Posts may be Vietnamese or English.
            Reply with a single JSON object and nothing else (no markdown, no explanation):
            {"topics": [...], "toxic": false}
            "topics": at most 3 values chosen ONLY from: %s.
            "toxic": true only for hate speech, harassment, sexual content or graphic violence.
            """.formatted(String.join(", ", ALLOWED_TOPICS.stream().sorted().toList()));

    public record TagResult(List<String> topics, boolean toxic) {
        public static TagResult empty() {
            return new TagResult(List.of("other"), false);
        }
    }

    public sealed interface Outcome {
        record Done(TagResult result) implements Outcome {
        }

        record Retry(Duration delay, String reason, boolean consumesAttempt) implements Outcome {
        }

        record Fail(String reason) implements Outcome {
        }
    }

    private final ChatClient chatClient;
    private final StringRedisTemplate redis;
    private final GeminiRateLimiter limiter;
    private final AiRetryQueueService retryQueue;
    private final AiProperties props;
    private final MeterRegistry metrics;

    private final ExecutorService executor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "ai-tagging");
        t.setDaemon(true);
        return t;
    });

    public PostTaggingService(ChatClient.Builder builder,
                              StringRedisTemplate redis,
                              GeminiRateLimiter limiter,
                              AiRetryQueueService retryQueue,
                              AiProperties props,
                              MeterRegistry metrics) {
        this.chatClient = builder.build();
        this.redis = redis;
        this.limiter = limiter;
        this.retryQueue = retryQueue;
        this.props = props;
        this.metrics = metrics;
    }

    public void tagPost(String postId, String content, String privacy) {
        if (postId == null) {
            return;
        }
        retryQueue.cancel(postId);

        if ("PRIVATE".equalsIgnoreCase(privacy) || content == null || content.isBlank()) {
            save(postId, TagResult.empty());
            return;
        }

        switch (process(postId, content)) {
            case Outcome.Done d -> save(postId, d.result());
            case Outcome.Retry r -> retryQueue.enqueue(postId, content, r.consumesAttempt() ? 1 : 0, r.delay());
            case Outcome.Fail f -> retryQueue.deadLetter(postId, 1, f.reason());
        }
    }

    public void deleteTags(String postId) {
        if (postId != null) {
            retryQueue.cancel(postId); // tránh retry "hồi sinh" tag của post đã xóa
            redis.delete(AI_KEY_PREFIX + postId);
        }
    }

    public Outcome process(String postId, String content) {
        if (!limiter.tryAcquire()) {
            count("retry");
            return new Outcome.Retry(limiter.retryAfter(), "local-rate-limit", false);
        }

        String text = content.length() > MAX_CONTENT_CHARS ? content.substring(0, MAX_CONTENT_CHARS) : content;
        CompletableFuture<String> future = CompletableFuture.supplyAsync(
                () -> chatClient.prompt().system(SYSTEM_PROMPT).user(text).call().content(), executor);
        try {
            TagResult result = parse(future.get(props.timeoutSeconds(), TimeUnit.SECONDS));
            count("done");
            return new Outcome.Done(result);
        } catch (TimeoutException e) {
            future.cancel(true);
            log.warn("LLM timeout for post {}", postId);
            count("retry");
            return new Outcome.Retry(props.retry().transientDelay(), "timeout", true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            count("retry");
            return new Outcome.Retry(props.retry().transientDelay(), "interrupted", false);
        } catch (ExecutionException e) {
            return classifyFailure(postId, e.getCause() != null ? e.getCause() : e);
        }
    }

    private Outcome classifyFailure(String postId, Throwable t) {
        String msg = String.valueOf(t.getMessage());
        log.warn("LLM call failed for post {}: {}", postId, firstLine(msg));

        if (msg.contains("429") || msg.contains("RESOURCE_EXHAUSTED")) {
            Duration delay = parseRetryDelay(msg).orElse(props.retry().rateLimitDelay());
            limiter.startCooldown(delay); // mọi instance cùng dừng gọi Gemini
            count("retry");
            return new Outcome.Retry(delay, "429", true);
        }
        if (t instanceof NonTransientAiException) { // 400/401/403/404: thử lại cũng vô ích
            count("fail");
            return new Outcome.Fail(firstLine(msg));
        }
        count("retry"); // 5xx, lỗi mạng...
        return new Outcome.Retry(props.retry().transientDelay(), firstLine(msg), true);
    }

    static Optional<Duration> parseRetryDelay(String msg) {
        Matcher m = RETRY_IN.matcher(msg);
        if (m.find()) {
            long seconds = (long) Math.ceil(Double.parseDouble(m.group(1))) + 3;
            return Optional.of(Duration.ofSeconds(seconds));
        }
        return Optional.empty();
    }

    public void save(String postId, TagResult result) {
        String key = AI_KEY_PREFIX + postId;
        redis.opsForHash().putAll(key, Map.of(
                "topics", String.join(",", result.topics()),
                "toxic", String.valueOf(result.toxic())));
        redis.expire(key, AI_TTL);
        log.info("Tagged post {} -> {} toxic={}", postId, result.topics(), result.toxic());
    }

    public void saveFallback(String postId) {
        save(postId, TagResult.empty());
    }

    private void count(String outcome) {
        metrics.counter("ai.tagging", "outcome", outcome).increment();
    }

    private static String firstLine(String s) {
        int i = s.indexOf('\n');
        String line = i < 0 ? s : s.substring(0, i);
        return line.length() > 200 ? line.substring(0, 200) : line;
    }

    static TagResult parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return TagResult.empty();
        }
        String json = raw.strip();
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return TagResult.empty();
        }
        try {
            JsonNode node = MAPPER.readTree(json.substring(start, end + 1));
            Set<String> topics = new LinkedHashSet<>();
            JsonNode arr = node.get("topics");
            if (arr != null && arr.isArray()) {
                for (JsonNode t : arr) {
                    String v = t.asText("").trim().toLowerCase();
                    if (ALLOWED_TOPICS.contains(v) && topics.size() < MAX_TOPICS) {
                        topics.add(v);
                    }
                }
            }
            if (topics.isEmpty()) {
                topics.add("other");
            }
            return new TagResult(List.copyOf(topics), node.path("toxic").asBoolean(false));
        } catch (Exception e) {
            return TagResult.empty();
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}