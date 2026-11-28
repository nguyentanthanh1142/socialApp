package com.ntt.feed_service.service;

import com.ntt.common_lib.dto.CachedPostDTO;
import com.ntt.common_lib.enums.PostPrivacy;
import com.ntt.feed_service.repository.httpClient.RelationClient;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class FeedCache {

    RelationClient relationClient;
    RedisTemplate<String, CachedPostDTO> cachedPostDTORedisTemplate;
    RedisTemplate<String, String> redisTemplate;

    private static final String FEED_KEY_PREFIX = "feed:zset:";
    private static final String POST_KEY_PREFIX = "cached_post:";
    private static final int MAX_FEED_SIZE = 1000;
    private static final Duration POST_CACHE_TTL = Duration.ofDays(30);


    public void pushToFollowersFeed(String userId, CachedPostDTO cachedPostDTO) {
        cachePost(cachedPostDTO);
        distribute(userId, cachedPostDTO);
    }


    public void updateCachedPost(CachedPostDTO cachedPostDTO) {
        cachePost(cachedPostDTO);

        PostPrivacy privacy = cachedPostDTO.getPrivacy();
        if (privacy == null) {
            return;
        }

        if (PostPrivacy.PRIVATE.equals(privacy)) {
            for (String friendId : getFriends(cachedPostDTO.getOwnerId())) {
                redisTemplate.opsForZSet().remove(FEED_KEY_PREFIX + friendId, cachedPostDTO.getId());
            }
        } else {
            distribute(cachedPostDTO.getOwnerId(), cachedPostDTO);
        }
    }

    public void removePostFromFeed(String userId, String postId) {
        cachedPostDTORedisTemplate.delete(POST_KEY_PREFIX + postId);

        Set<String> targets = new LinkedHashSet<>();
        targets.add(userId);
        targets.addAll(getFriends(userId));

        for (String targetUser : targets) {
            redisTemplate.opsForZSet().remove(FEED_KEY_PREFIX + targetUser, postId);
        }
    }

    private void cachePost(CachedPostDTO cachedPostDTO) {
        cachedPostDTORedisTemplate.opsForValue()
                .set(POST_KEY_PREFIX + cachedPostDTO.getId(), cachedPostDTO, POST_CACHE_TTL);
    }

    private void distribute(String userId, CachedPostDTO cachedPostDTO) {
        Set<String> targets = new LinkedHashSet<>();
        targets.add(userId);

        PostPrivacy privacy = cachedPostDTO.getPrivacy();
        if (PostPrivacy.PUBLIC.equals(privacy) || PostPrivacy.FRIENDS.equals(privacy)) {
            targets.addAll(getFriends(userId));
        }

        Instant createdAt = cachedPostDTO.getCreatedAt() != null ? cachedPostDTO.getCreatedAt() : Instant.now();
        double score = createdAt.toEpochMilli();

        for (String target : targets) {
            String feedKey = FEED_KEY_PREFIX + target;
            redisTemplate.opsForZSet().add(feedKey, cachedPostDTO.getId(), score);

            long size = Objects.requireNonNullElse(redisTemplate.opsForZSet().zCard(feedKey), 0L);
            if (size > MAX_FEED_SIZE) {
                redisTemplate.opsForZSet().removeRange(feedKey, 0, size - MAX_FEED_SIZE - 1);
            }
        }
    }


    private List<String> getFriends(String userId) {
        List<String> result = relationClient.getFollowers(userId).getResult();
        return result == null ? List.of() : result;
    }
}
