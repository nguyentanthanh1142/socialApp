package com.ntt.feed_service.service;

import com.ntt.common_lib.dto.ApiResponse;
import com.ntt.common_lib.dto.CachedPostDTO;
import com.ntt.common_lib.enums.PostPrivacy;
import com.ntt.feed_service.repository.httpClient.RelationClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FeedCacheTest {

    @Mock
    private RelationClient relationClient;
    @Mock
    private RedisTemplate<String, CachedPostDTO> cachedPostDTORedisTemplate;
    @Mock
    private RedisTemplate<String, String> redisTemplate;
    @Mock
    private ValueOperations<String, CachedPostDTO> cachedPostValueOperations;
    @Mock
    private ZSetOperations<String, String> zSetOperations;
    private FeedCache feedCache;

    @BeforeEach
    void setUp() {
        feedCache = new FeedCache(relationClient, cachedPostDTORedisTemplate, redisTemplate);
    }

    @Test
    @DisplayName("Lưu bài viết công khai vào feed của chủ sở hữu và người theo dõi")
    void pushToFollowersFeed_publicPost_cachesAndDistributesToOwnerAndFollowers() {
        // Given
        CachedPostDTO post = buildPost("post-1", "owner-1", PostPrivacy.PUBLIC, Instant.ofEpochMilli(1234));
        when(cachedPostDTORedisTemplate.opsForValue()).thenReturn(cachedPostValueOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(relationClient.getFollowers("owner-1"))
                .thenReturn(ApiResponse.<List<String>>builder().result(List.of("friend-1", "friend-2")).build());
        when(zSetOperations.zCard("feed:zset:owner-1")).thenReturn(1L);
        when(zSetOperations.zCard("feed:zset:friend-1")).thenReturn(2L);
        when(zSetOperations.zCard("feed:zset:friend-2")).thenReturn(3L);

        // When
        feedCache.pushToFollowersFeed("owner-1", post);

        // Then
        verify(cachedPostValueOperations).set("cached_post:post-1", post, Duration.ofDays(30));
        verify(zSetOperations).add("feed:zset:owner-1", "post-1", 1234.0);
        verify(zSetOperations).add("feed:zset:friend-1", "post-1", 1234.0);
        verify(zSetOperations).add("feed:zset:friend-2", "post-1", 1234.0);
        verify(zSetOperations, never()).removeRange(anyString(), anyLong(), anyLong());
    }

    @Test
    @DisplayName("Chỉ phân phối bài viết riêng tư cho chủ sở hữu")
    void pushToFollowersFeed_privatePost_onlyDistributesToOwnerAndUsesCurrentTimeWhenMissing() {
        // Given
        CachedPostDTO post = buildPost("post-private", "owner-1", PostPrivacy.PRIVATE, null);
        when(cachedPostDTORedisTemplate.opsForValue()).thenReturn(cachedPostValueOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(zSetOperations.zCard("feed:zset:owner-1")).thenReturn(0L);

        // When
        long before = System.currentTimeMillis();
        feedCache.pushToFollowersFeed("owner-1", post);
        long after = System.currentTimeMillis();

        // Then
        ArgumentCaptor<Double> score = ArgumentCaptor.forClass(Double.class);
        verify(zSetOperations).add(eq("feed:zset:owner-1"), eq("post-private"), score.capture());
        assertThat(score.getValue()).isBetween((double) before, (double) after);
        verify(relationClient, never()).getFollowers(anyString());
        verify(cachedPostValueOperations).set("cached_post:post-private", post, Duration.ofDays(30));
    }

    @Test
    @DisplayName("Giới hạn kích thước feed khi phân phối bài viết bạn bè")
    void pushToFollowersFeed_friendsPost_trimsOldestEntriesWhenFeedExceedsLimit() {
        // Given
        CachedPostDTO post = buildPost("post-2", "owner-2", PostPrivacy.FRIENDS, Instant.ofEpochMilli(5000));
        when(cachedPostDTORedisTemplate.opsForValue()).thenReturn(cachedPostValueOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(relationClient.getFollowers("owner-2"))
                .thenReturn(ApiResponse.<List<String>>builder().result(List.of("friend-3")).build());
        when(zSetOperations.zCard("feed:zset:owner-2")).thenReturn(1002L);
        when(zSetOperations.zCard("feed:zset:friend-3")).thenReturn(null);

        // When
        feedCache.pushToFollowersFeed("owner-2", post);

        // Then
        verify(zSetOperations).removeRange("feed:zset:owner-2", 0, 1);
        verify(zSetOperations, never()).removeRange("feed:zset:friend-3", 0, 1);
        verify(zSetOperations).add("feed:zset:friend-3", "post-2", 5000.0);
    }

    @Test
    @DisplayName("Chỉ làm mới cache khi quyền riêng tư chưa xác định")
    void updateCachedPost_nullPrivacy_onlyRefreshesPostCache() {
        // Given
        CachedPostDTO post = buildPost("post-3", "owner-3", null, Instant.ofEpochMilli(3000));
        when(cachedPostDTORedisTemplate.opsForValue()).thenReturn(cachedPostValueOperations);

        // When
        feedCache.updateCachedPost(post);

        // Then
        verify(cachedPostValueOperations).set("cached_post:post-3", post, Duration.ofDays(30));
        verifyNoInteractions(relationClient, redisTemplate);
    }

    @Test
    @DisplayName("Xóa bài viết riêng tư khỏi feed của người theo dõi")
    void updateCachedPost_privatePost_removesFromAllFollowerFeeds() {
        // Given
        CachedPostDTO post = buildPost("post-4", "owner-4", PostPrivacy.PRIVATE, Instant.ofEpochMilli(4000));
        when(cachedPostDTORedisTemplate.opsForValue()).thenReturn(cachedPostValueOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(relationClient.getFollowers("owner-4"))
                .thenReturn(ApiResponse.<List<String>>builder().result(List.of("friend-4", "friend-5")).build());

        // When
        feedCache.updateCachedPost(post);

        // Then
        verify(zSetOperations).remove("feed:zset:friend-4", "post-4");
        verify(zSetOperations).remove("feed:zset:friend-5", "post-4");
        verify(zSetOperations, never()).add(anyString(), anyString(), anyDouble());
    }

    @Test
    @DisplayName("Phân phối lại bài viết công khai sau khi cập nhật")
    void updateCachedPost_publicPost_distributesToOwnerAndFollowers() {
        // Given
        CachedPostDTO post = buildPost("post-5", "owner-5", PostPrivacy.PUBLIC, Instant.ofEpochMilli(5000));
        when(cachedPostDTORedisTemplate.opsForValue()).thenReturn(cachedPostValueOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(relationClient.getFollowers("owner-5"))
                .thenReturn(ApiResponse.<List<String>>builder().result(List.of("friend-6")).build());
        when(zSetOperations.zCard(anyString())).thenReturn(1L);

        // When
        feedCache.updateCachedPost(post);

        // Then
        verify(zSetOperations).add("feed:zset:owner-5", "post-5", 5000.0);
        verify(zSetOperations).add("feed:zset:friend-6", "post-5", 5000.0);
        verify(cachedPostValueOperations).set("cached_post:post-5", post, Duration.ofDays(30));
    }

    @Test
    @DisplayName("Phân phối bài viết bạn bè cho chủ sở hữu khi không có người theo dõi")
    void updateCachedPost_friendsPostWithoutFollowers_distributesOnlyToOwner() {
        // Given
        CachedPostDTO post = buildPost("post-6", "owner-6", PostPrivacy.FRIENDS, Instant.ofEpochMilli(6000));
        when(cachedPostDTORedisTemplate.opsForValue()).thenReturn(cachedPostValueOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(relationClient.getFollowers("owner-6"))
                .thenReturn(ApiResponse.<List<String>>builder().result(null).build());
        when(zSetOperations.zCard("feed:zset:owner-6")).thenReturn(1L);

        // When
        feedCache.updateCachedPost(post);

        // Then
        verify(zSetOperations).add("feed:zset:owner-6", "post-6", 6000.0);
        verify(zSetOperations, never()).add(eq("feed:zset:null"), anyString(), anyDouble());
    }

    @Test
    @DisplayName("Xóa bài viết khỏi cache và feed của chủ sở hữu, người theo dõi")
    void removePostFromFeed_ownerAndFollowers_removesCachedPostAndDeduplicatedFeedEntries() {
        // Given
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(relationClient.getFollowers("owner-7"))
                .thenReturn(ApiResponse.<List<String>>builder()
                        .result(List.of("owner-7", "friend-7", "friend-7"))
                        .build());

        // When
        feedCache.removePostFromFeed("owner-7", "post-7");

        // Then
        verify(cachedPostDTORedisTemplate).delete("cached_post:post-7");
        verify(zSetOperations).remove("feed:zset:owner-7", "post-7");
        verify(zSetOperations).remove("feed:zset:friend-7", "post-7");
        verifyNoMoreInteractions(zSetOperations);
    }

    @Test
    @DisplayName("Vẫn xóa khỏi feed chủ sở hữu khi danh sách người theo dõi rỗng")
    void removePostFromFeed_relationReturnsNullList_stillRemovesOwnerEntry() {
        // Given
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(relationClient.getFollowers("owner-8"))
                .thenReturn(ApiResponse.<List<String>>builder().result(null).build());

        // When
        feedCache.removePostFromFeed("owner-8", "post-8");

        // Then
        verify(cachedPostDTORedisTemplate).delete("cached_post:post-8");
        verify(zSetOperations).remove("feed:zset:owner-8", "post-8");
    }

    private CachedPostDTO buildPost(String id, String ownerId, PostPrivacy privacy, Instant createdAt) {
        return CachedPostDTO.builder()
                .id(id)
                .ownerId(ownerId)
                .content("Feed content")
                .privacy(privacy)
                .createdAt(createdAt)
                .build();
    }
}
