package com.ntt.notification_service.service;

import com.ntt.common_lib.dto.CachedPostDTO;
import com.ntt.common_lib.dto.FileResponse;
import com.ntt.common_lib.dto.PageResponse;
import com.ntt.common_lib.dto.UserProfileDTO;
import com.ntt.common_lib.enums.EntityType;
import com.ntt.common_lib.enums.NotificationType;
import com.ntt.common_lib.event.DomainNotificationEvent;
import com.ntt.notification_service.cache.PostCacheService;
import com.ntt.notification_service.cache.UserProfileCacheImpl;
import com.ntt.notification_service.dto.response.NotificationResponse;
import com.ntt.notification_service.entity.Notification;
import com.ntt.notification_service.mapper.NotificationMapper;
import com.ntt.notification_service.repository.NotificationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final String USER_ID = "user-1";
    private static final String ACTOR_ID = "actor-1";
    private static final String POST_ID = "post-1";
    private static final String NOTIFICATION_TOPIC = "notification-created";

    @Mock
    private NotificationMapper notificationMapper;
    @Mock
    private UserProfileCacheImpl userProfileCache;
    @Mock
    private PostCacheService postCacheService;
    @Mock
    private NotificationRepository repository;
    @Mock
    private KafkaTemplate<String, DomainNotificationEvent> kafkaTemplate;
    @Mock
    private Authentication authentication;

    @InjectMocks
    private NotificationService service;

    @BeforeEach
    void setUpSecurityContext() {
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Phân trang và ánh xạ thông báo thành công")
    void getNotifications_validPage_mapsNotificationsAndReturnsPageMetadata() {
        // Given
        when(authentication.getName()).thenReturn(USER_ID);
        Notification likeNotification = buildNotification("notification-1", NotificationType.LIKE, false);
        Notification commentNotification = buildNotification("notification-2", NotificationType.COMMENT, true);
        commentNotification.setActorId("actor-2");
        commentNotification.setPostId("post-2");
        PageRequest requestedPage = PageRequest.of(1, 2, Sort.by("createdAt").descending());
        when(repository.findAllByUserId(eq(USER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(likeNotification, commentNotification), requestedPage, 5));
        when(userProfileCache.getUserProfile(ACTOR_ID))
                .thenReturn(UserProfileDTO.builder().userId(ACTOR_ID).username("actor").avatarUrl("avatar.png").build());
        when(userProfileCache.getUserProfile("actor-2")).thenReturn(null);
        when(postCacheService.getPost(POST_ID)).thenReturn(CachedPostDTO.builder()
                .id(POST_ID)
                .content("x".repeat(120))
                .files(List.of(FileResponse.builder().url("thumbnail.png").build()))
                .build());
        when(postCacheService.getPost("post-2")).thenReturn(CachedPostDTO.builder()
                .id("post-2")
                .content(null)
                .files(List.of())
                .build());

        // When
        PageResponse<NotificationResponse> result = service.getNotifications(2, 2);

        // Then
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAllByUserId(eq(USER_ID), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(2);
        assertThat(pageableCaptor.getValue().getSort()).isEqualTo(Sort.by("createdAt").descending());
        assertThat(result.getCurrentPage()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(2);
        assertThat(result.getTotalElements()).isEqualTo(5);
        assertThat(result.getTotalPages()).isEqualTo(3);
        assertThat(result.getData()).hasSize(2);
        assertThat(result.getData().get(0).getActor().getId()).isEqualTo(ACTOR_ID);
        assertThat(result.getData().get(0).getActor().getName()).isEqualTo("actor");
        assertThat(result.getData().get(0).getActor().getAvatarUrl()).isEqualTo("avatar.png");
        assertThat(result.getData().get(0).getEntity().getType()).isEqualTo(EntityType.POST);
        assertThat(result.getData().get(0).getEntity().getContentPreview()).hasSize(100);
        assertThat(result.getData().get(0).getEntity().getThumbnailUrl()).isEqualTo("thumbnail.png");
        assertThat(result.getData().get(1).getActor().getName()).isEqualTo("Người dùng");
        assertThat(result.getData().get(1).getEntity().getContentPreview()).isEmpty();
        assertThat(result.getData().get(1).getEntity().getThumbnailUrl()).isNull();
        verify(userProfileCache).getUserProfile(ACTOR_ID);
        verify(userProfileCache).getUserProfile("actor-2");
        verify(postCacheService).getPost(POST_ID);
        verify(postCacheService).getPost("post-2");
    }

    @Test
    @DisplayName("Từ chối số trang không hợp lệ trước khi truy vấn")
    void getNotifications_pageZero_throwsIllegalArgumentExceptionWithoutQuery() {
        // Given
        when(authentication.getName()).thenReturn(USER_ID);

        // When
        Throwable thrown = catchThrowable(() -> service.getNotifications(0, 10));

        // Then
        assertThat(thrown).isExactlyInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("Từ chối kích thước trang không hợp lệ trước khi truy vấn")
    void getNotifications_zeroSize_throwsIllegalArgumentExceptionWithoutQuery() {
        // Given
        when(authentication.getName()).thenReturn(USER_ID);

        // When
        Throwable thrown = catchThrowable(() -> service.getNotifications(1, 0));

        // Then
        assertThat(thrown).isExactlyInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("Lấy danh sách chưa đọc và dùng thông tin mặc định khi thiếu dữ liệu")
    void getUnreadNotifications_unreadItems_mapsFallbackAndMissingPost() {
        // Given
        when(authentication.getName()).thenReturn(USER_ID);
        Notification followNotification = buildNotification("notification-1", NotificationType.FOLLOW, false);
        Notification likeNotification = buildNotification("notification-2", NotificationType.LIKE, false);
        likeNotification.setActorId("actor-2");
        likeNotification.setPostId("post-2");
        when(repository.findByUserIdAndReadIsFalse(USER_ID))
                .thenReturn(List.of(followNotification, likeNotification));
        when(userProfileCache.getUserProfile(ACTOR_ID)).thenReturn(null);
        when(userProfileCache.getUserProfile("actor-2"))
                .thenReturn(UserProfileDTO.builder().username("second-actor").build());
        when(postCacheService.getPost("post-2")).thenReturn(null);

        // When
        List<NotificationResponse> result = service.getUnreadNotifications();

        // Then
        assertThat(result).hasSize(2);
        assertThat(result.get(0).getActor().getName()).isEqualTo("Người dùng");
        assertThat(result.get(0).getEntity()).isNull();
        assertThat(result.get(1).getActor().getName()).isEqualTo("second-actor");
        assertThat(result.get(1).getEntity()).isNull();
        verify(repository).findByUserIdAndReadIsFalse(USER_ID);
        verify(postCacheService).getPost("post-2");
        verify(postCacheService, never()).getPost(POST_ID);
    }

    @Test
    @DisplayName("Tạo thông báo mới với thời điểm hiện tại và trạng thái chưa đọc")
    void createNotification_newUniqueNotification_savesUnreadNotification() {
        // Given
        Notification notification = buildNotification(null, NotificationType.LIKE, true);
        when(repository.existsByPostIdAndUserIdAndActorIdAndType(POST_ID, USER_ID, ACTOR_ID, NotificationType.LIKE))
                .thenReturn(false);
        when(repository.save(notification)).thenReturn(notification);
        Instant beforeCreate = Instant.now();

        // When
        Optional<Notification> result = service.createNotification(notification);

        // Then
        Instant afterCreate = Instant.now();
        assertThat(result).containsSame(notification);
        assertThat(notification.getCreatedAt()).isBetween(beforeCreate, afterCreate);
        assertThat(notification.isRead()).isFalse();
        verify(repository).existsByPostIdAndUserIdAndActorIdAndType(POST_ID, USER_ID, ACTOR_ID, NotificationType.LIKE);
        verify(repository).save(notification);
    }

    @Test
    @DisplayName("Không lưu thông báo trùng lặp")
    void createNotification_duplicateNotification_returnsEmptyWithoutSaving() {
        // Given
        Notification notification = buildNotification(null, NotificationType.LIKE, false);
        when(repository.existsByPostIdAndUserIdAndActorIdAndType(POST_ID, USER_ID, ACTOR_ID, NotificationType.LIKE))
                .thenReturn(true);

        // When
        Optional<Notification> result = service.createNotification(notification);

        // Then
        assertThat(result).isEmpty();
        assertThat(notification.getCreatedAt()).isEqualTo(Instant.parse("2025-01-01T00:00:00Z"));
        verify(repository, never()).save(any(Notification.class));
    }

    @Test
    @DisplayName("Không nhận đối tượng thông báo null")
    void createNotification_nullNotification_throwsNullPointerExceptionWithoutRepositoryCalls() {
        // Given
        Notification notification = null;

        // When
        Throwable thrown = catchThrowable(() -> service.createNotification(notification));

        // Then
        assertThat(thrown).isExactlyInstanceOf(NullPointerException.class);
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("Xử lý sự kiện thích và phát thông báo mới")
    void handlePostLikedEvent_newNotification_savesLikeAndPublishesEvent() {
        // Given
        DomainNotificationEvent event = buildEvent("event content");
        when(repository.existsByPostIdAndUserIdAndActorIdAndType(POST_ID, USER_ID, ACTOR_ID, NotificationType.LIKE))
                .thenReturn(false);
        when(repository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(kafkaTemplate.send(NOTIFICATION_TOPIC, event)).thenReturn(CompletableFuture.completedFuture(null));

        // When
        service.handlePostLikedEvent(event);

        // Then
        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(repository).existsByPostIdAndUserIdAndActorIdAndType(POST_ID, USER_ID, ACTOR_ID, NotificationType.LIKE);
        verify(repository).save(notificationCaptor.capture());
        assertThat(notificationCaptor.getValue().getPostId()).isEqualTo(POST_ID);
        assertThat(notificationCaptor.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(notificationCaptor.getValue().getActorId()).isEqualTo(ACTOR_ID);
        assertThat(notificationCaptor.getValue().getType()).isEqualTo(NotificationType.LIKE);
        assertThat(notificationCaptor.getValue().getContent()).isNull();
        assertThat(notificationCaptor.getValue().isRead()).isFalse();
        assertThat(notificationCaptor.getValue().getCreatedAt()).isNotNull();
        verify(kafkaTemplate).send(NOTIFICATION_TOPIC, event);
    }

    @Test
    @DisplayName("Xử lý sự kiện bình luận và giữ nội dung bình luận")
    void handleCommentEvent_newNotification_savesCommentAndPublishesEvent() {
        // Given
        DomainNotificationEvent event = buildEvent("Nội dung bình luận");
        when(repository.existsByPostIdAndUserIdAndActorIdAndType(POST_ID, USER_ID, ACTOR_ID, NotificationType.COMMENT))
                .thenReturn(false);
        when(repository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(kafkaTemplate.send(NOTIFICATION_TOPIC, event)).thenReturn(CompletableFuture.completedFuture(null));

        // When
        service.handleCommentEvent(event);

        // Then
        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(repository).existsByPostIdAndUserIdAndActorIdAndType(POST_ID, USER_ID, ACTOR_ID, NotificationType.COMMENT);
        verify(repository).save(notificationCaptor.capture());
        assertThat(notificationCaptor.getValue().getType()).isEqualTo(NotificationType.COMMENT);
        assertThat(notificationCaptor.getValue().getContent()).isEqualTo("Nội dung bình luận");
        assertThat(notificationCaptor.getValue().getPostId()).isEqualTo(POST_ID);
        assertThat(notificationCaptor.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(notificationCaptor.getValue().getActorId()).isEqualTo(ACTOR_ID);
        verify(kafkaTemplate).send(NOTIFICATION_TOPIC, event);
    }

    @Test
    @DisplayName("Không phát sự kiện khi thông báo tương tự đã tồn tại")
    void handleCommentEvent_duplicateNotification_doesNotSaveOrPublish() {
        // Given
        DomainNotificationEvent event = buildEvent("Nội dung bình luận");
        when(repository.existsByPostIdAndUserIdAndActorIdAndType(POST_ID, USER_ID, ACTOR_ID, NotificationType.COMMENT))
                .thenReturn(true);

        // When
        service.handleCommentEvent(event);

        // Then
        verify(repository).existsByPostIdAndUserIdAndActorIdAndType(POST_ID, USER_ID, ACTOR_ID, NotificationType.COMMENT);
        verify(repository, never()).save(any(Notification.class));
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    @DisplayName("Từ chối sự kiện thích null trước khi thực hiện thao tác bên ngoài")
    void handlePostLikedEvent_nullEvent_throwsNullPointerExceptionWithoutSideEffects() {
        // Given
        DomainNotificationEvent event = null;

        // When
        Throwable thrown = catchThrowable(() -> service.handlePostLikedEvent(event));

        // Then
        assertThat(thrown).isExactlyInstanceOf(NullPointerException.class);
        verifyNoInteractions(repository, kafkaTemplate);
    }

    @Test
    @DisplayName("Đánh dấu tất cả thông báo chưa đọc là đã đọc")
    void markAsReadForCurrentUser_unreadItems_marksAndSavesAll() {
        // Given
        when(authentication.getName()).thenReturn(USER_ID);
        List<Notification> notifications = List.of(
                buildNotification("notification-1", NotificationType.LIKE, false),
                buildNotification("notification-2", NotificationType.COMMENT, false));
        when(repository.findByUserIdAndReadIsFalse(USER_ID)).thenReturn(notifications);
        when(repository.saveAll(notifications)).thenReturn(notifications);

        // When
        service.markAsReadForCurrentUser();

        // Then
        assertThat(notifications).allSatisfy(notification -> assertThat(notification.isRead()).isTrue());
        verify(repository).findByUserIdAndReadIsFalse(USER_ID);
        verify(repository).saveAll(notifications);
    }

    @Test
    @DisplayName("Không lưu khi không có thông báo chưa đọc")
    void markAsReadForCurrentUser_noUnreadItems_returnsWithoutSaving() {
        // Given
        when(authentication.getName()).thenReturn(USER_ID);
        when(repository.findByUserIdAndReadIsFalse(USER_ID)).thenReturn(List.of());

        // When
        service.markAsReadForCurrentUser();

        // Then
        verify(repository).findByUserIdAndReadIsFalse(USER_ID);
        verify(repository, never()).saveAll(anyList());
    }

    @Test
    @DisplayName("Đếm thông báo chưa đọc của người dùng hiện tại")
    void getUnreadCount_existingUnreadItems_returnsRepositoryCount() {
        // Given
        when(authentication.getName()).thenReturn(USER_ID);
        when(repository.countByUserIdAndReadIsFalse(USER_ID)).thenReturn(7L);

        // When
        long result = service.getUnreadCount();

        // Then
        assertThat(result).isEqualTo(7L);
        verify(repository).countByUserIdAndReadIsFalse(USER_ID);
    }

    @Test
    @DisplayName("Thiếu xác thực khi lấy số lượng chưa đọc")
    void getUnreadCount_missingAuthentication_throwsNullPointerExceptionWithoutQuery() {
        // Given
        SecurityContextHolder.clearContext();

        // When
        Throwable thrown = catchThrowable(service::getUnreadCount);

        // Then
        assertThat(thrown).isExactlyInstanceOf(NullPointerException.class);
        verifyNoInteractions(repository);
    }

    private Notification buildNotification(String id, NotificationType type, boolean read) {
        return Notification.builder()
                .id(id)
                .userId(USER_ID)
                .actorId(ACTOR_ID)
                .postId(POST_ID)
                .type(type)
                .content("notification content")
                .read(read)
                .createdAt(Instant.parse("2025-01-01T00:00:00Z"))
                .build();
    }

    private DomainNotificationEvent buildEvent(String content) {
        return DomainNotificationEvent.builder()
                .userId(USER_ID)
                .actorId(ACTOR_ID)
                .postId(POST_ID)
                .type(NotificationType.COMMENT)
                .content(content)
                .build();
    }
}
