package com.ntt.feed_service.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.common_lib.dto.CachedPostDTO;
import com.ntt.common_lib.dto.UserProfileDTO;
import com.ntt.feed_service.cache.PostCacheService;
import com.ntt.feed_service.cache.UserProfileCacheImpl;
import com.ntt.feed_service.dto.response.FeedPageResponse;
import com.ntt.feed_service.dto.response.FeedResponse;
import com.ntt.feed_service.redis.RedisScripts;
import com.ntt.feed_service.repository.httpClient.RelationClient;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class FeedService {

    RedisTemplate<String, String> redisTemplate;
    RedisTemplate<String, Object> redisObjectTemplate;

    RelationClient relationClient;
    UserProfileCacheImpl userProfileCache;
    PostCacheService postCacheService;
    RedisScripts redisScripts;
    ObjectMapper objectMapper;

    private static final String FEED_KEY_PREFIX = "feed:zset:";
    private static final String MARK_READ_PREFIX = "feed:read:";
    private static final String LIKE_KEY = "post:likes:";
    private static final String CHECKPOINT_KEY_PREFIX = "feed:checkpoint:";
    private static final String AI_KEY_PREFIX = "post:ai:";
    private static final String INTEREST_KEY_PREFIX = "user:interest:";
    private static final int INTEREST_WINDOW = 100;
    private static final Duration INTEREST_TTL = Duration.ofMinutes(5);

    private record AiTags(List<String> topics, boolean toxic) {
        static final AiTags NONE = new AiTags(List.of(), false);
    }

    public FeedPageResponse<FeedResponse> getMyFeeds(Double checkpoint, int size) {
        return getMyFeeds(checkpoint, size, "recent");
    }

    public FeedPageResponse<FeedResponse> getMyFeeds(Double checkpoint, int size, String sort) {
        var userId = SecurityContextHolder.getContext().getAuthentication().getName();
        String feedKey = FEED_KEY_PREFIX + userId;

        double queryCheckpoint = (checkpoint != null) ? checkpoint : Double.MAX_VALUE;

        Set<ZSetOperations.TypedTuple<String>> postTuples = redisTemplate.opsForZSet()
                .reverseRangeByScoreWithScores(feedKey, Double.NEGATIVE_INFINITY, queryCheckpoint, 0, size);

        if (postTuples == null || postTuples.isEmpty()) {
            return FeedPageResponse.<FeedResponse>builder()
                    .totalElements(0)
                    .totalPages(0)
                    .pageSize(size)
                    .data(List.of())
                    .hasNext(false)
                    .build();
        }
        List<String> postIds = postTuples.stream().map(ZSetOperations.TypedTuple::getValue).toList();

        List<CachedPostDTO> cachedPostDTOS = postIds.stream()
                .map(postCacheService::getPost)
                .filter(Objects::nonNull)
                .filter(post -> {
                    if (post.getPrivacy() != null && "PRIVATE".equalsIgnoreCase(post.getPrivacy().name())) {
                        return post.getOwnerId().equals(userId);
                    }
                    return true;
                })
                .filter(post -> {
                    AiTags tags = getAiTags(post.getId());
                    boolean mine = userId.equals(post.getOwnerId());
                    return !(tags.toxic() && !mine);
                })
                .toList();

        List<CachedPostDTO> ordered = "smart".equalsIgnoreCase(sort)
                ? rankSmart(userId, feedKey, cachedPostDTOS)
                : cachedPostDTOS;

        List<FeedResponse> feeds = ordered.stream()
                .map(post -> {
                    String authorName = "User";
                    String authorAvatar = "";
                    String username = "";
                    UserProfileDTO profile = userProfileCache.getUserProfile(post.getOwnerId());

                    username = (profile != null && profile.getUsername() != null)
                            ? profile.getUsername()
                            : "";
                    if (profile != null) {
                        if (profile.getFullName() != null && !profile.getFullName().isBlank()) {
                            authorName = profile.getFullName();
                        } else if (profile.getUsername() != null && !profile.getUsername().isBlank()) {
                            authorName = profile.getUsername();
                        }

                        if (profile.getAvatarUrl() != null) {
                            authorAvatar = profile.getAvatarUrl();
                        }
                    }

                    AiTags aiTags = getAiTags(post.getId());

                    return FeedResponse.builder()
                            .postId(post.getId())
                            .userId(post.getOwnerId())
                            .content(post.getContent())
                            .likeCount(getLikeCountFromRedis(post.getId()))
                            .createdAt(post.getCreatedAt())
                            .liked(isUserLiked(post.getId(), userId))
                            .commentCount(post.getCommentCount())
                            .files(post.getFiles())
                            .score(postTuples.stream()
                                    .filter(t -> t.getValue().equals(post.getId()))
                                    .findFirst()
                                    .map(ZSetOperations.TypedTuple::getScore)
                                    .orElse(0.0))
                            .name(authorName)
                            .avatarUrl(authorAvatar)
                            .username(username)
                            .isRead(isPostRead(post.getId(), userId))
                            .isMine(post.getOwnerId() != null && post.getOwnerId().equals(userId))
                            .topics(aiTags.topics()) // Gắn danh sách topics vào Response
                            .toxic(aiTags.toxic())     // Gắn trạng thái toxic
                            .build();
                })
                .toList();

        Double minScore = postTuples.stream()
                .map(ZSetOperations.TypedTuple::getScore)
                .filter(Objects::nonNull)
                .min(Double::compareTo)
                .orElse(null);

        double nextCheckpoint = (minScore != null) ? minScore - 1 : queryCheckpoint;
        boolean hasNext = postTuples.size() == size;
        long totalElements = Optional.ofNullable(redisTemplate.opsForZSet().zCard(feedKey)).orElse(0L);

        return FeedPageResponse.<FeedResponse>builder()
                .data(feeds)
                .totalElements(totalElements)
                .pageSize(size)
                .nextCheckpoint(nextCheckpoint)
                .hasNext(hasNext)
                .build();
    }

    public List<String> getMyFollowers() {
        String userId = SecurityContextHolder.getContext().getAuthentication().getName();
        return getFollowersSafe(userId);
    }

    public void markRead(List<String> postIds) {
        String userId = SecurityContextHolder.getContext().getAuthentication().getName();
        String key = MARK_READ_PREFIX + userId;

        redisTemplate.opsForSet().add(key, postIds.toArray(new String[0]));
        redisTemplate.expire(key, Duration.ofDays(7));
        log.info("Marked read postIds: {}", postIds);
    }

    public void updateCheckpoint(String lastPostId) {
        var userId = SecurityContextHolder.getContext().getAuthentication().getName();
        String feedKey = FEED_KEY_PREFIX + userId;
        String checkPointKey = CHECKPOINT_KEY_PREFIX + userId;

        Double score = redisTemplate.opsForZSet().score(feedKey, lastPostId);
        if (score != null) {
            redisTemplate.opsForValue().set(checkPointKey, String.valueOf(score));
            log.info("Updated checkpoint for user {} -> {}", userId, score);
        } else {
            log.warn("Cannot update checkpoint: post {} not found in feed {}", lastPostId, feedKey);
        }
    }

    private List<String> getFollowersSafe(String userId) {
        try {
            List<String> r = relationClient.getFollowers(userId).getResult();
            return r == null ? List.of() : r;
        } catch (Exception e) {
            log.error("Cannot load friends of {}", userId, e);
            return List.of();
        }
    }

    private List<CachedPostDTO> rankSmart(String userId, String feedKey, List<CachedPostDTO> posts) {
        try {
            Map<String, Double> interest = loadInterest(userId, feedKey);
            double totalInterest = interest.values().stream().mapToDouble(Double::doubleValue).sum();
            Instant now = Instant.now();
            Map<String, Double> scores = new HashMap<>();

            for (CachedPostDTO post : posts) {
                AiTags tags = getAiTags(post.getId());
                double ageHours = post.getCreatedAt() == null
                        ? 0
                        : Math.max(0, Duration.between(post.getCreatedAt(), now).toMinutes() / 60.0);
                double recency = Math.exp(-ageHours / 24.0);
                double likes = Math.min(1.0, Math.log1p(getLikeCountFromRedis(post.getId())) / Math.log1p(20));
                double affinity = 0;
                if (totalInterest > 0) {
                    double matched = tags.topics().stream().mapToDouble(t -> interest.getOrDefault(t, 0.0)).sum();
                    affinity = Math.min(1.0, matched / totalInterest);
                }
                boolean mine = userId.equals(post.getOwnerId());
                double penalty = (tags.toxic() && !mine) ? 1.0 : 0.0;

                scores.put(post.getId(), 0.5 * recency + 0.2 * likes + 0.3 * affinity - penalty);
            }

            List<CachedPostDTO> sorted = new ArrayList<>(posts);
            sorted.sort(Comparator.comparingDouble((CachedPostDTO p) -> scores.getOrDefault(p.getId(), 0.0)).reversed());
            return sorted;
        } catch (Exception e) {
            log.warn("Smart ranking failed, falling back to chronological order", e);
            return posts;
        }
    }

    private Map<String, Double> loadInterest(String userId, String feedKey) {
        String key = INTEREST_KEY_PREFIX + userId;
        Map<Object, Object> cached = redisTemplate.opsForHash().entries(key);
        Map<String, Double> interest = new HashMap<>();
        if (!cached.isEmpty()) {
            cached.forEach((k, v) -> {
                if (!"_".equals(k)) {
                    interest.put(String.valueOf(k), Double.parseDouble(String.valueOf(v)));
                }
            });
            return interest;
        }

        Set<String> ids = redisTemplate.opsForZSet().reverseRange(feedKey, 0, INTEREST_WINDOW - 1);
        if (ids != null) {
            for (String id : ids) {
                if (isUserLiked(id, userId)) {
                    for (String topic : getAiTags(id).topics()) {
                        interest.merge(topic, 1.0, Double::sum);
                    }
                }
            }
        }

        Map<String, String> toStore = new HashMap<>();
        toStore.put("_", "0");
        interest.forEach((t, c) -> toStore.put(t, String.valueOf(c)));
        redisTemplate.opsForHash().putAll(key, toStore);
        redisTemplate.expire(key, INTEREST_TTL);
        return interest;
    }

    private AiTags getAiTags(String postId) {
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(AI_KEY_PREFIX + postId);
        if (entries.isEmpty()) {
            return AiTags.NONE;
        }
        String topics = String.valueOf(entries.getOrDefault("topics", ""));
        boolean toxic = "true".equalsIgnoreCase(String.valueOf(entries.getOrDefault("toxic", "false")));
        List<String> list = topics.isBlank() ? List.of() : Arrays.asList(topics.split(","));
        return new AiTags(list, toxic);
    }

    private Long getLikeCountFromRedis(String postId) {
        Long count = redisTemplate.opsForSet().size(LIKE_KEY + postId);
        return count != null ? count : 0L;
    }

    private boolean isUserLiked(String postId, String userId) {
        Boolean liked = redisTemplate.opsForSet().isMember(LIKE_KEY + postId, userId);
        return Boolean.TRUE.equals(liked);
    }

    private boolean isPostRead(String postId, String userId) {
        String readKey = MARK_READ_PREFIX + userId;
        Boolean isMember = redisTemplate.opsForSet().isMember(readKey, postId);
        return Boolean.TRUE.equals(isMember);
    }
}