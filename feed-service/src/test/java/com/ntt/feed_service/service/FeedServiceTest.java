package com.ntt.feed_service.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.common_lib.dto.ApiResponse;
import com.ntt.common_lib.dto.CachedPostDTO;
import com.ntt.common_lib.dto.UserProfileDTO;
import com.ntt.common_lib.enums.PostPrivacy;
import com.ntt.feed_service.cache.PostCacheService;
import com.ntt.feed_service.cache.UserProfileCacheImpl;
import com.ntt.feed_service.dto.response.FeedPageResponse;
import com.ntt.feed_service.dto.response.FeedResponse;
import com.ntt.feed_service.redis.RedisScripts;
import com.ntt.feed_service.repository.httpClient.RelationClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FeedServiceTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;
    @Mock
    private RedisTemplate<String, Object> redisObjectTemplate;
    @Mock
    private RelationClient relationClient;
    @Mock
    private UserProfileCacheImpl userProfileCache;
    @Mock
    private PostCacheService postCacheService;
    @Mock
    private RedisScripts redisScripts;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private Authentication authentication;
    @Mock
    private ZSetOperations<String, String> zSetOperations;
    @Mock
    private SetOperations<String, String> setOperations;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private HashOperations<String, Object, Object> hashOperations;
    private FeedService feedService;

    @BeforeEach
    void setUpSecurityContext() {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        feedService = new FeedService(
                redisTemplate,
                redisObjectTemplate,
                relationClient,
                userProfileCache,
                postCacheService,
                redisScripts,
                objectMapper);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Trả feed rỗng khi không có bài viết")
    void getMyFeeds_emptyFeed_returnsEmptyPage() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(zSetOperations.reverseRangeByScoreWithScores(
                "feed:zset:user-1", Double.NEGATIVE_INFINITY, Double.MAX_VALUE, 0, 5))
                .thenReturn(Set.of());

        // When
        FeedPageResponse<FeedResponse> page = feedService.getMyFeeds(null, 5);

        // Then
        assertThat(page.getData()).isEmpty();
        assertThat(page.getTotalElements()).isZero();
        assertThat(page.getTotalPages()).isZero();
        assertThat(page.getPageSize()).isEqualTo(5);
        assertThat(page.isHasNext()).isFalse();
        verify(zSetOperations, never()).zCard(anyString());
    }

    @Test
    @DisplayName("Trả feed rỗng khi Redis không trả về tập bài viết")
    void getMyFeeds_redisReturnsNull_returnsEmptyPage() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(zSetOperations.reverseRangeByScoreWithScores(
                "feed:zset:user-1", Double.NEGATIVE_INFINITY, 25.0, 0, 3))
                .thenReturn(null);

        // When
        FeedPageResponse<FeedResponse> page = feedService.getMyFeeds(25.0, 3, "recent");

        // Then
        assertThat(page.getData()).isEmpty();
        assertThat(page.getPageSize()).isEqualTo(3);
        assertThat(page.isHasNext()).isFalse();
        verifyNoInteractions(postCacheService, userProfileCache);
    }

    @Test
    @DisplayName("Trả feed kèm thông tin bài viết và tác giả")
    void getMyFeeds_postsAndProfileExist_returnsEnrichedFeedPage() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        ZSetOperations.TypedTuple<String> tuple = buildTuple("post-1", 42.0);
        when(zSetOperations.reverseRangeByScoreWithScores(
                "feed:zset:user-1", Double.NEGATIVE_INFINITY, 100.0, 0, 1))
                .thenReturn(Set.of(tuple));
        CachedPostDTO post = buildPost("post-1", "author-1", PostPrivacy.PUBLIC, Instant.ofEpochMilli(42000));
        when(postCacheService.getPost("post-1")).thenReturn(post);
        when(hashOperations.entries("post:ai:post-1"))
                .thenReturn(Map.of("topics", "tech,news", "toxic", "false"));
        when(userProfileCache.getUserProfile("author-1")).thenReturn(UserProfileDTO.builder()
                .userId("author-1")
                .username("author")
                .fullName("Author Name")
                .avatarUrl("https://cdn.example/avatar.png")
                .build());
        when(setOperations.size("post:likes:post-1")).thenReturn(7L);
        when(setOperations.isMember("post:likes:post-1", "user-1")).thenReturn(true);
        when(setOperations.isMember("feed:read:user-1", "post-1")).thenReturn(true);
        when(zSetOperations.zCard("feed:zset:user-1")).thenReturn(9L);

        // When
        FeedPageResponse<FeedResponse> page = feedService.getMyFeeds(100.0, 1, "recent");

        // Then
        assertThat(page.getTotalElements()).isEqualTo(9L);
        assertThat(page.getPageSize()).isEqualTo(1);
        assertThat(page.getNextCheckpoint()).isEqualTo(41.0);
        assertThat(page.isHasNext()).isTrue();
        assertThat(page.getData()).singleElement().satisfies(feed -> {
            assertThat(feed.getPostId()).isEqualTo("post-1");
            assertThat(feed.getUserId()).isEqualTo("author-1");
            assertThat(feed.getName()).isEqualTo("Author Name");
            assertThat(feed.getUsername()).isEqualTo("author");
            assertThat(feed.getAvatarUrl()).isEqualTo("https://cdn.example/avatar.png");
            assertThat(feed.getScore()).isEqualTo(42.0);
            assertThat(feed.getLikeCount()).isEqualTo(7L);
            assertThat(feed.isLiked()).isTrue();
            assertThat(feed.isRead()).isTrue();
            assertThat(feed.isMine()).isFalse();
            assertThat(feed.getTopics()).containsExactly("tech", "news");
            assertThat(feed.isToxic()).isFalse();
        });
        verify(postCacheService).getPost("post-1");
        verify(userProfileCache).getUserProfile("author-1");
    }

    @Test
    @DisplayName("Bỏ bài viết không còn tồn tại, riêng tư của người khác hoặc độc hại")
    void getMyFeeds_ineligiblePosts_filtersPostsAndKeepsOwnPrivatePost() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        Set<ZSetOperations.TypedTuple<String>> tuples = new LinkedHashSet<>(List.of(
                buildTuple("missing", 5.0),
                buildTuple("private-other", 4.0),
                buildTuple("toxic-other", 3.0),
                buildTuple("private-mine", 2.0)));
        when(zSetOperations.reverseRangeByScoreWithScores(
                "feed:zset:user-1", Double.NEGATIVE_INFINITY, Double.MAX_VALUE, 0, 4))
                .thenReturn(tuples);
        when(postCacheService.getPost("missing")).thenReturn(null);
        when(postCacheService.getPost("private-other"))
                .thenReturn(buildPost("private-other", "author-2", PostPrivacy.PRIVATE, Instant.EPOCH));
        when(postCacheService.getPost("toxic-other"))
                .thenReturn(buildPost("toxic-other", "author-3", PostPrivacy.PUBLIC, Instant.EPOCH));
        when(postCacheService.getPost("private-mine"))
                .thenReturn(buildPost("private-mine", "user-1", PostPrivacy.PRIVATE, Instant.EPOCH));
        when(hashOperations.entries("post:ai:toxic-other"))
                .thenReturn(Map.of("topics", "unsafe", "toxic", "true"));
        when(hashOperations.entries("post:ai:private-mine")).thenReturn(Map.of());
        when(userProfileCache.getUserProfile("user-1")).thenReturn(null);
        when(setOperations.size("post:likes:private-mine")).thenReturn(null);
        when(setOperations.isMember("post:likes:private-mine", "user-1")).thenReturn(null);
        when(setOperations.isMember("feed:read:user-1", "private-mine")).thenReturn(null);
        when(zSetOperations.zCard("feed:zset:user-1")).thenReturn(4L);

        // When
        FeedPageResponse<FeedResponse> page = feedService.getMyFeeds(null, 4, "recent");

        // Then
        assertThat(page.getData()).singleElement().satisfies(feed -> {
            assertThat(feed.getPostId()).isEqualTo("private-mine");
            assertThat(feed.getName()).isEqualTo("User");
            assertThat(feed.getAvatarUrl()).isEmpty();
            assertThat(feed.getUsername()).isEmpty();
            assertThat(feed.getLikeCount()).isZero();
            assertThat(feed.isLiked()).isFalse();
            assertThat(feed.isRead()).isFalse();
            assertThat(feed.isMine()).isTrue();
        });
        verify(userProfileCache).getUserProfile("user-1");
        verify(userProfileCache, never()).getUserProfile("author-2");
        verify(userProfileCache, never()).getUserProfile("author-3");
    }

    @Test
    @DisplayName("Dùng tên đăng nhập khi hồ sơ không có họ tên")
    void getMyFeeds_profileHasNoFullName_usesUsernameAsAuthorName() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        ZSetOperations.TypedTuple<String> postTuple = buildTuple("post-2", 10.0);
        when(zSetOperations.reverseRangeByScoreWithScores(
                "feed:zset:user-1", Double.NEGATIVE_INFINITY, Double.MAX_VALUE, 0, 2))
                .thenReturn(Set.of(postTuple));
        when(postCacheService.getPost("post-2"))
                .thenReturn(buildPost("post-2", "author-2", PostPrivacy.FRIENDS, Instant.EPOCH));
        when(hashOperations.entries("post:ai:post-2")).thenReturn(Map.of());
        when(userProfileCache.getUserProfile("author-2")).thenReturn(UserProfileDTO.builder()
                .username("username")
                .fullName(" ")
                .avatarUrl(null)
                .build());
        when(setOperations.size("post:likes:post-2")).thenReturn(0L);
        when(setOperations.isMember("post:likes:post-2", "user-1")).thenReturn(false);
        when(setOperations.isMember("feed:read:user-1", "post-2")).thenReturn(false);
        when(zSetOperations.zCard("feed:zset:user-1")).thenReturn(1L);

        // When
        FeedPageResponse<FeedResponse> page = feedService.getMyFeeds(null, 2);

        // Then
        assertThat(page.getData()).singleElement().satisfies(feed -> {
            assertThat(feed.getName()).isEqualTo("username");
            assertThat(feed.getUsername()).isEqualTo("username");
            assertThat(feed.getAvatarUrl()).isEmpty();
        });
    }

    @Test
    @DisplayName("Xếp hạng thông minh ưu tiên bài viết cùng chủ đề quan tâm")
    void getMyFeeds_smartSort_ordersByCachedInterest() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        Set<ZSetOperations.TypedTuple<String>> tuples = new LinkedHashSet<>(List.of(
                buildTuple("neutral", 20.0), buildTuple("matched", 10.0)));
        when(zSetOperations.reverseRangeByScoreWithScores(
                "feed:zset:user-1", Double.NEGATIVE_INFINITY, Double.MAX_VALUE, 0, 2))
                .thenReturn(tuples);
        when(postCacheService.getPost("neutral"))
                .thenReturn(buildPost("neutral", "author-2", PostPrivacy.PUBLIC, Instant.now()));
        when(postCacheService.getPost("matched"))
                .thenReturn(buildPost("matched", "author-3", PostPrivacy.PUBLIC, Instant.now()));
        when(hashOperations.entries("post:ai:neutral"))
                .thenReturn(Map.of("topics", "music", "toxic", "false"));
        when(hashOperations.entries("post:ai:matched"))
                .thenReturn(Map.of("topics", "sports", "toxic", "false"));
        when(hashOperations.entries("user:interest:user-1")).thenReturn(Map.of("sports", "5"));
        when(userProfileCache.getUserProfile("author-2")).thenReturn(null);
        when(userProfileCache.getUserProfile("author-3")).thenReturn(null);
        when(setOperations.size("post:likes:neutral")).thenReturn(0L);
        when(setOperations.size("post:likes:matched")).thenReturn(0L);
        when(setOperations.isMember("post:likes:neutral", "user-1")).thenReturn(false);
        when(setOperations.isMember("post:likes:matched", "user-1")).thenReturn(false);
        when(setOperations.isMember("feed:read:user-1", "neutral")).thenReturn(false);
        when(setOperations.isMember("feed:read:user-1", "matched")).thenReturn(false);
        when(zSetOperations.zCard("feed:zset:user-1")).thenReturn(2L);

        // When
        FeedPageResponse<FeedResponse> page = feedService.getMyFeeds(null, 2, "SMART");

        // Then
        assertThat(page.getData()).extracting(FeedResponse::getPostId)
                .containsExactly("matched", "neutral");
        verify(hashOperations, never()).putAll(eq("user:interest:user-1"), anyMap());
        verify(redisTemplate, never()).expire("user:interest:user-1", Duration.ofMinutes(5));
    }

    @Test
    @DisplayName("Tính và lưu mối quan tâm khi bộ nhớ đệm chưa có dữ liệu")
    void getMyFeeds_smartSortWithoutCachedInterest_computesAndCachesInterest() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        ZSetOperations.TypedTuple<String> likedPostTuple = buildTuple("liked-post", 1.0);
        when(zSetOperations.reverseRangeByScoreWithScores(
                "feed:zset:user-1", Double.NEGATIVE_INFINITY, Double.MAX_VALUE, 0, 1))
                .thenReturn(Set.of(likedPostTuple));
        when(zSetOperations.reverseRange("feed:zset:user-1", 0, 99))
                .thenReturn(new LinkedHashSet<>(List.of("liked-post", "other-post")));
        when(postCacheService.getPost("liked-post"))
                .thenReturn(buildPost("liked-post", "author-2", PostPrivacy.PUBLIC, Instant.now()));
        when(hashOperations.entries("user:interest:user-1")).thenReturn(Map.of());
        when(hashOperations.entries("post:ai:liked-post"))
                .thenReturn(Map.of("topics", "art,music", "toxic", "false"));
        when(setOperations.isMember("post:likes:liked-post", "user-1")).thenReturn(true);
        when(setOperations.isMember("post:likes:other-post", "user-1")).thenReturn(false);
        when(setOperations.size("post:likes:liked-post")).thenReturn(0L);
        when(setOperations.isMember("feed:read:user-1", "liked-post")).thenReturn(false);
        when(userProfileCache.getUserProfile("author-2")).thenReturn(null);
        when(zSetOperations.zCard("feed:zset:user-1")).thenReturn(1L);

        // When
        feedService.getMyFeeds(null, 1, "smart");

        // Then
        ArgumentCaptor<Map<String, String>> interestCaptor = ArgumentCaptor.forClass(Map.class);
        verify(hashOperations).putAll(eq("user:interest:user-1"), interestCaptor.capture());
        assertThat(interestCaptor.getValue()).containsEntry("_", "0")
                .containsEntry("art", "1.0")
                .containsEntry("music", "1.0");
        verify(redisTemplate).expire("user:interest:user-1", Duration.ofMinutes(5));
    }

    @Test
    @DisplayName("Trả danh sách người theo dõi")
    void getMyFollowers_relationReturnsFollowers_returnsResult() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(relationClient.getFollowers("user-1"))
                .thenReturn(ApiResponse.<List<String>>builder().result(List.of("follower-1", "follower-2")).build());

        // When
        List<String> followers = feedService.getMyFollowers();

        // Then
        assertThat(followers).containsExactly("follower-1", "follower-2");
        verify(relationClient).getFollowers("user-1");
    }

    @Test
    @DisplayName("Trả danh sách rỗng khi dịch vụ quan hệ lỗi")
    void getMyFollowers_relationThrowsException_returnsEmptyList() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(relationClient.getFollowers("user-1")).thenThrow(new IllegalStateException("relation unavailable"));

        // When
        List<String> followers = feedService.getMyFollowers();

        // Then
        assertThat(followers).isEmpty();
        verify(relationClient).getFollowers("user-1");
    }

    @Test
    @DisplayName("Trả danh sách rỗng khi kết quả quan hệ không có dữ liệu")
    void getMyFollowers_relationReturnsNullResult_returnsEmptyList() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(relationClient.getFollowers("user-1"))
                .thenReturn(ApiResponse.<List<String>>builder().result(null).build());

        // When
        List<String> followers = feedService.getMyFollowers();

        // Then
        assertThat(followers).isEmpty();
        verify(relationClient).getFollowers("user-1");
    }

    @Test
    @DisplayName("Đánh dấu bài viết đã đọc và đặt thời hạn lưu")
    void markRead_validPostIds_addsIdsAndSetsExpiration() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        List<String> postIds = List.of("post-1", "post-2");

        // When
        feedService.markRead(postIds);

        // Then
        verify(setOperations).add("feed:read:user-1", "post-1", "post-2");
        verify(redisTemplate).expire("feed:read:user-1", Duration.ofDays(7));
    }

    @Test
    @DisplayName("Cập nhật checkpoint khi bài viết có trong feed")
    void updateCheckpoint_postExists_storesItsScore() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(zSetOperations.score("feed:zset:user-1", "post-1")).thenReturn(12.5);

        // When
        feedService.updateCheckpoint("post-1");

        // Then
        verify(valueOperations).set("feed:checkpoint:user-1", "12.5");
    }

    @Test
    @DisplayName("Không ghi checkpoint khi bài viết không có trong feed")
    void updateCheckpoint_postDoesNotExist_doesNotStoreCheckpoint() {
        // Given
        when(authentication.getName()).thenReturn("user-1");
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(zSetOperations.score("feed:zset:user-1", "post-missing")).thenReturn(null);

        // When
        feedService.updateCheckpoint("post-missing");

        // Then
        verify(redisTemplate, never()).opsForValue();
        verifyNoInteractions(valueOperations);
    }

    @Test
    @DisplayName("Báo lỗi khi không có thông tin xác thực")
    void getMyFollowers_missingAuthentication_throwsNullPointerException() {
        // Given
        SecurityContextHolder.clearContext();

        // When
        Throwable exception = catchThrowable(() -> feedService.getMyFollowers());

        // Then
        assertThat(exception).isInstanceOf(NullPointerException.class);
        verifyNoInteractions(relationClient);
    }

    @Test
    @DisplayName("Báo lỗi khi Authentication là null")
    void getMyFollowers_nullAuthentication_throwsNullPointerException() {
        // Given
        SecurityContextHolder.setContext(SecurityContextHolder.createEmptyContext());

        // When
        Throwable exception = catchThrowable(() -> feedService.getMyFollowers());

        // Then
        assertThat(exception).isInstanceOf(NullPointerException.class);
        verifyNoInteractions(relationClient);
    }

    private CachedPostDTO buildPost(String id, String ownerId, PostPrivacy privacy, Instant createdAt) {
        return CachedPostDTO.builder()
                .id(id)
                .ownerId(ownerId)
                .content("Post " + id)
                .commentCount(3L)
                .privacy(privacy)
                .createdAt(createdAt)
                .build();
    }

    private ZSetOperations.TypedTuple<String> buildTuple(String postId, double score) {
        @SuppressWarnings("unchecked")
        ZSetOperations.TypedTuple<String> tuple = mock(ZSetOperations.TypedTuple.class);
        when(tuple.getValue()).thenReturn(postId);
        when(tuple.getScore()).thenReturn(score);
        return tuple;
    }
}
