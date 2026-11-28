package com.ntt.feed_ai_service.service;

import com.ntt.feed_ai_service.configuration.AiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Chỉ lo lưu trữ hàng đợi retry (không gọi LLM, không phụ thuộc PostTaggingService).
 *
 * Cấu trúc Redis:
 *  - ai:retry:delay        ZSET  member = postId, score = thời điểm được phép chạy (epoch ms)
 *  - ai:retry:processing   ZSET  member = postId, score = hạn xử lý (visibility timeout)
 *  - ai:retry:task:{id}    HASH  content, attempts (TTL = taskTtl)
 *  - ai:retry:dead-letter  LIST  các task bị bỏ (giữ tối đa 1000)
 *
 * Mỗi post chỉ có tối đa 1 task (member = postId), event mới ghi đè event cũ.
 * Task được "claim" nguyên tử sang processing; crash giữa chừng thì sau visibility timeout
 * task tự quay lại delay queue, không bị mất.
 */
@Service
public class AiRetryQueueService {

    private static final Logger log = LoggerFactory.getLogger(AiRetryQueueService.class);

    private static final String DELAY_KEY = "ai:retry:delay";
    private static final String PROCESSING_KEY = "ai:retry:processing";
    private static final String TASK_PREFIX = "ai:retry:task:";
    private static final String DEAD_LETTER_KEY = "ai:retry:dead-letter";
    private static final int DEAD_LETTER_MAX = 1000;

    private static final String CLAIM_LUA = """
            local ids = redis.call('ZRANGEBYSCORE', KEYS[1], '-inf', ARGV[1], 'LIMIT', 0, tonumber(ARGV[3]))
            for _, id in ipairs(ids) do
              redis.call('ZREM', KEYS[1], id)
              redis.call('ZADD', KEYS[2], ARGV[2], id)
            end
            return ids
            """;

    private static final String RECLAIM_LUA = """
            local ids = redis.call('ZRANGEBYSCORE', KEYS[1], '-inf', ARGV[1])
            for _, id in ipairs(ids) do
              redis.call('ZREM', KEYS[1], id)
              redis.call('ZADD', KEYS[2], ARGV[1], id)
            end
            return #ids
            """;

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> CLAIM_SCRIPT = new DefaultRedisScript<>(CLAIM_LUA, List.class);
    private static final DefaultRedisScript<Long> RECLAIM_SCRIPT = new DefaultRedisScript<>(RECLAIM_LUA, Long.class);

    public record Task(String postId, String content, int attempts) {
    }

    private final StringRedisTemplate redis;
    private final AiProperties props;

    public AiRetryQueueService(StringRedisTemplate redis, AiProperties props) {
        this.redis = redis;
        this.props = props;
    }

    /** Task mới (từ Kafka event): ghi đè task cũ của cùng post, đặt lại số lần thử. */
    public void enqueue(String postId, String content, int attempts, Duration delay) {
        String key = TASK_PREFIX + postId;
        redis.opsForHash().putAll(key, Map.of("content", content, "attempts", String.valueOf(attempts)));
        redis.expire(key, props.retry().taskTtl());
        redis.opsForZSet().add(DELAY_KEY, postId, dueAt(delay));
        log.info("Enqueued post {} for retry in {}s (attempts so far: {})", postId, delay.toSeconds(), attempts);
    }

    /** Hẹn lại task đang xử lý. ZADD trước ZREM để không có khoảnh khắc nào task biến mất. */
    public void reschedule(String postId, int attempts, Duration delay) {
        String key = TASK_PREFIX + postId;
        redis.opsForHash().put(key, "attempts", String.valueOf(attempts));
        redis.opsForZSet().add(DELAY_KEY, postId, dueAt(delay));
        redis.opsForZSet().remove(PROCESSING_KEY, postId);
        log.info("Rescheduled post {} in {}s (attempts: {})", postId, delay.toSeconds(), attempts);
    }

    /** Xong việc: bỏ khỏi processing, xóa nội dung nếu không có event mới xếp hàng lại. */
    public void complete(String postId) {
        redis.opsForZSet().remove(PROCESSING_KEY, postId);
        if (redis.opsForZSet().score(DELAY_KEY, postId) == null) {
            redis.delete(TASK_PREFIX + postId);
        }
    }

    /** Post bị xóa hoặc có event mới: hủy mọi retry đang chờ. */
    public void cancel(String postId) {
        redis.opsForZSet().remove(DELAY_KEY, postId);
        redis.opsForZSet().remove(PROCESSING_KEY, postId);
        redis.delete(TASK_PREFIX + postId);
    }

    public Optional<Task> load(String postId) {
        Map<Object, Object> data = redis.opsForHash().entries(TASK_PREFIX + postId);
        Object content = data.get("content");
        if (content == null) {
            return Optional.empty();
        }
        int attempts = Integer.parseInt(String.valueOf(data.getOrDefault("attempts", "0")));
        return Optional.of(new Task(postId, content.toString(), attempts));
    }

    @SuppressWarnings("unchecked")
    public List<String> claimDue(int limit) {
        long now = System.currentTimeMillis();
        long deadline = now + props.retry().visibilityTimeout().toMillis();
        List<String> ids = redis.execute(CLAIM_SCRIPT, List.of(DELAY_KEY, PROCESSING_KEY),
                String.valueOf(now), String.valueOf(deadline), String.valueOf(limit));
        return ids == null ? List.of() : ids;
    }

    /** Task đang xử lý mà quá hạn (app chết giữa chừng) thì trả về delay queue. */
    public void reclaimStale() {
        Long moved = redis.execute(RECLAIM_SCRIPT, List.of(PROCESSING_KEY, DELAY_KEY),
                String.valueOf(System.currentTimeMillis()));
        if (moved != null && moved > 0) {
            log.warn("Reclaimed {} stale retry task(s) from processing", moved);
        }
    }

    public void deadLetter(String postId, int attempts, String reason) {
        String entry = "{\"postId\":\"%s\",\"attempts\":%d,\"reason\":\"%s\",\"at\":\"%s\"}"
                .formatted(postId, attempts, reason.replace("\"", "'"), Instant.now());
        redis.opsForList().leftPush(DEAD_LETTER_KEY, entry);
        redis.opsForList().trim(DEAD_LETTER_KEY, 0, DEAD_LETTER_MAX - 1);
        log.error("Dead-lettered post {} after {} attempt(s): {}", postId, attempts, reason);
    }

    public long size() {
        Long n = redis.opsForZSet().zCard(DELAY_KEY);
        return n == null ? 0 : n;
    }

    private static double dueAt(Duration delay) {
        return System.currentTimeMillis() + delay.toMillis();
    }
}