package com.ntt.post_service.service;

import com.ntt.common_lib.event.DomainNotificationEvent;
import com.ntt.post_service.enitity.Post;
import com.ntt.post_service.repository.PostRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LikeServiceTest {

    private static final String CURRENT_USER_ID = "testUser";
    private static final String POST_OWNER_ID = "postOwner";
    private static final String POST_ID = "post123";
    private static final String LIKE_KEY = "post:likes:" + POST_ID;
    private static final String TRACK_KEY = "post:liked_posts";
    private static final String TOPIC_POST_LIKED = "post-liked";

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private SetOperations<String, String> setOperations;

    @Mock
    private PostRepository postRepository;

    @Mock
    private KafkaTemplate<String, DomainNotificationEvent> kafkaTemplate;

    @InjectMocks
    private LikeService likeService;

    @Captor
    private ArgumentCaptor<DomainNotificationEvent> eventCaptor;

    @Captor
    private ArgumentCaptor<List<Post>> postsCaptor;

    @BeforeEach
    void setUp() {
        Authentication authentication = mock(Authentication.class);
        lenient().when(authentication.getName()).thenReturn(CURRENT_USER_ID);

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication);
        SecurityContextHolder.setContext(securityContext);

        lenient().when(redisTemplate.opsForSet()).thenReturn(setOperations);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Thích bài viết thành công và gửi sự kiện Kafka khi chưa like")
    void toggleLikes_notLikedYet_likesPostAndPublishesEvent() {
        // Given
        Post post = Post.builder()
                .id(POST_ID)
                .userId(POST_OWNER_ID)
                .build();
        when(setOperations.isMember(LIKE_KEY, CURRENT_USER_ID)).thenReturn(false);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));

        // When
        boolean result = likeService.toggleLikes(POST_ID);

        // Then
        assertThat(result).isTrue();
        verify(setOperations).add(LIKE_KEY, CURRENT_USER_ID);
        verify(setOperations).add(TRACK_KEY, POST_ID);
        verify(kafkaTemplate).send(eq(TOPIC_POST_LIKED), eventCaptor.capture());

        DomainNotificationEvent sentEvent = eventCaptor.getValue();
        assertThat(sentEvent.getPostId()).isEqualTo(POST_ID);
        assertThat(sentEvent.getActorId()).isEqualTo(CURRENT_USER_ID);
        assertThat(sentEvent.getUserId()).isEqualTo(POST_OWNER_ID);
        assertThat(sentEvent.getContent()).contains(CURRENT_USER_ID);
    }

    @Test
    @DisplayName("Bỏ thích bài viết thành công khi người dùng đã like")
    void toggleLikes_alreadyLiked_unlikesPostWithoutPublishingEvent() {
        // Given
        when(setOperations.isMember(LIKE_KEY, CURRENT_USER_ID)).thenReturn(true);

        // When
        boolean result = likeService.toggleLikes(POST_ID);

        // Then
        assertThat(result).isFalse();
        verify(setOperations).remove(LIKE_KEY, CURRENT_USER_ID);
        verify(setOperations).add(TRACK_KEY, POST_ID);
        verify(postRepository, never()).findById(any());
        verify(kafkaTemplate, never()).send(any(), any());
    }

    @Test
    @DisplayName("Ném RuntimeException khi bài viết không tồn tại sau khi ghi Redis set")
    void toggleLikes_postNotFound_throwsRuntimeException() {
        // Given
        String invalidPostId = "invalidPostId";
        String invalidKey = "post:likes:" + invalidPostId;
        when(setOperations.isMember(invalidKey, CURRENT_USER_ID)).thenReturn(false);
        when(postRepository.findById(invalidPostId)).thenReturn(Optional.empty());

        // When
        var thrown = assertThatThrownBy(() -> likeService.toggleLikes(invalidPostId));

        // Then
        thrown.isInstanceOf(RuntimeException.class)
                .hasMessage("Post not found");
        verify(setOperations).add(invalidKey, CURRENT_USER_ID);
        verify(setOperations).add(TRACK_KEY, invalidPostId);
        verify(kafkaTemplate, never()).send(any(), any());
    }

    @Test
    @DisplayName("Trả về số lượt thích theo postId")
    void getLikeCount_validPostId_returnsCount() {
        // Given
        when(setOperations.size(LIKE_KEY)).thenReturn(5L);

        // When
        Long likeCount = likeService.getLikeCount(POST_ID);

        // Then
        assertThat(likeCount).isEqualTo(5L);
    }

    @Test
    @DisplayName("Trả về 0 khi Redis trả về null cho key ghép từ postId null")
    void getLikeCount_nullPostId_returnsZero() {
        // Given
        when(setOperations.size("post:likes:null")).thenReturn(null);

        // When
        Long likeCount = likeService.getLikeCount(null);

        // Then
        assertThat(likeCount).isEqualTo(0L);
    }

    @Test
    @DisplayName("Đồng bộ danh sách like từ Redis sang MongoDB và xóa track key")
    void syncLikes_trackedPostsExist_savesUpdatedPostsAndDeletesTrackKey() {
        // Given
        Post post = Post.builder()
                .id(POST_ID)
                .userId(POST_OWNER_ID)
                .build();
        when(setOperations.members(TRACK_KEY)).thenReturn(Set.of(POST_ID));
        when(setOperations.members(LIKE_KEY)).thenReturn(Set.of(CURRENT_USER_ID, "user2"));
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));

        // When
        likeService.syncLikes();

        // Then
        verify(postRepository).saveAll(postsCaptor.capture());
        List<Post> savedPosts = postsCaptor.getValue();
        assertThat(savedPosts).hasSize(1);
        assertThat(savedPosts.getFirst().getLikes()).containsExactlyInAnyOrder(CURRENT_USER_ID, "user2");
        verify(redisTemplate).delete(TRACK_KEY);
    }

    @Test
    @DisplayName("Bỏ qua đồng bộ khi không có postId nào trong track key")
    void syncLikes_emptyTrackSet_doesNotSavePosts() {
        // Given
        when(setOperations.members(TRACK_KEY)).thenReturn(Set.of());

        // When
        likeService.syncLikes();

        // Then
        verify(postRepository, never()).saveAll(any());
        verify(redisTemplate, never()).delete(anyString());
    }

    @Test
    @DisplayName("Nuốt ngoại lệ khi scheduledSyncLikes gặp lỗi trong lúc sync")
    void scheduledSyncLikes_syncThrowsException_swallowsException() {
        // Given
        doThrow(new RuntimeException("Redis down")).when(setOperations).members(TRACK_KEY);

        // When & Then
        likeService.scheduledSyncLikes();
    }

    @Test
    @DisplayName("Trả về true khi người dùng đã like bài viết")
    void hasUserLiked_validInputs_returnsTrue() {
        // Given
        when(setOperations.isMember(LIKE_KEY, CURRENT_USER_ID)).thenReturn(true);

        // When
        boolean result = likeService.hasUserLiked(POST_ID, CURRENT_USER_ID);

        // Then
        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("Trả về false khi postId hoặc userId bị null")
    void hasUserLiked_nullInputs_returnsFalse() {
        // When
        boolean result = likeService.hasUserLiked(null, CURRENT_USER_ID);

        // Then
        assertThat(result).isFalse();
        verify(setOperations, never()).isMember(any(), any());
    }
}