package com.ntt.notification_service.service;

import com.ntt.common_lib.dto.ActorDTO;
import com.ntt.common_lib.dto.CachedPostDTO;
import com.ntt.common_lib.dto.EntityDTO;
import com.ntt.common_lib.dto.PageResponse;
import com.ntt.common_lib.enums.EntityType;
import com.ntt.common_lib.enums.NotificationType;
import com.ntt.common_lib.event.DomainNotificationEvent;
import com.ntt.notification_service.cache.PostCacheService;
import com.ntt.notification_service.cache.UserProfileCacheImpl;
import com.ntt.notification_service.dto.response.NotificationResponse;
import com.ntt.notification_service.entity.Notification;
import com.ntt.notification_service.mapper.NotificationMapper;
import com.ntt.notification_service.repository.NotificationRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class NotificationService {
    private final NotificationMapper notificationMapper;

    UserProfileCacheImpl userProfileCache;
    PostCacheService postCacheService;

    NotificationRepository repository;
    KafkaTemplate<String, DomainNotificationEvent> kafkaTemplate;


    public PageResponse<NotificationResponse> getNotifications(int page,int size) {
        String userId = SecurityContextHolder.getContext().getAuthentication().getName();

            Sort sort = Sort.by("createdAt").descending();
            Pageable pageable = PageRequest.of(page - 1, size,sort);
            var pageData = repository.findAllByUserId(userId, pageable);

            var postList = pageData.stream().map(this::mapToResponse).toList();

            return PageResponse.<NotificationResponse>builder()
                    .currentPage(page)
                    .pageSize(pageData.getSize())
                    .totalElements(pageData.getTotalElements())
                    .totalPages(pageData.getTotalPages())
                    .data(postList)
                    .build();
    }


    public List<NotificationResponse> getUnreadNotifications() {
        String userId = SecurityContextHolder.getContext().getAuthentication().getName();
        List<Notification> notifications = repository.findByUserIdAndReadIsFalse(userId);
        return notifications.stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional
    public Optional<Notification> createNotification(Notification notification) {
        boolean exists = repository.existsByPostIdAndUserIdAndActorIdAndType(
                notification.getPostId(),
                notification.getUserId(),
                notification.getActorId(),
                notification.getType()
        );

        if (exists) {
            return Optional.empty();
        }
        notification.setCreatedAt(Instant.now());
        notification.setRead(false);
        return Optional.of(repository.save(notification));
    }

    public void handlePostLikedEvent(DomainNotificationEvent event) {
        createAndSendNotifications(event, NotificationType.LIKE);
    }

    public void handleCommentEvent(DomainNotificationEvent event) {
        createAndSendNotifications(event, NotificationType.COMMENT);
    }

    @Transactional
    public void markAsReadForCurrentUser() {
        String userId = SecurityContextHolder.getContext().getAuthentication().getName();
        List<Notification> notifications = repository.findByUserIdAndReadIsFalse(userId);

        if (notifications.isEmpty()) {
            return;
        }
        notifications.forEach(n -> n.setRead(true));
        repository.saveAll(notifications);
    }
    public long getUnreadCount() {
        String userId = SecurityContextHolder.getContext().getAuthentication().getName();
        return repository.countByUserIdAndReadIsFalse(userId);
    }

    private NotificationResponse mapToResponse(Notification notification) {

        var actorProfile = userProfileCache.getUserProfile(notification.getActorId());

        var actorDTO = ActorDTO.builder()
                .id(notification.getActorId())
                .name(actorProfile != null ? actorProfile.getUsername() : "Người dùng")
                .avatarUrl(actorProfile != null ? actorProfile.getAvatarUrl() : null)
                .build();

        var entityDTO = getEntity(notification.getType(), notification.getPostId());

        return NotificationResponse.builder()
                .id(notification.getId())
                .actor(actorDTO)
                .entity(null)
                .type(notification.getType())
                .read(notification.isRead())
                .entity(entityDTO)
                .content(notification.getContent())
                .createdAt(notification.getCreatedAt())
                .build();
    }

    private void createAndSendNotifications(DomainNotificationEvent event,NotificationType type ){
        Notification notification = Notification.builder()
                .postId(event.getPostId())
                .userId(event.getUserId())
                .actorId(event.getActorId())
                .type(type)
                .content(type == NotificationType.COMMENT ? event.getContent() : null)
                .build();

        Optional<Notification> savedNotification = createNotification(notification);
        savedNotification.ifPresent(n -> {
            kafkaTemplate.send("notification-created", event);
            log.info("Published notification-created event for userId: {}", event.getUserId());
        });
    }

    private EntityDTO getEntity( NotificationType type,String entityId)
    {
        switch (type)
        {
            case LIKE, COMMENT:
                CachedPostDTO post =  postCacheService.getPost(entityId);
                if(post != null)
                {
                    String review = post.getContent() != null ? post.getContent()
                            .substring(0,Math.min(100, post.getContent().length())) : "";
                    String thumbnail = (post.getFiles() != null && !post.getFiles().isEmpty())
                            ? post.getFiles().getFirst().getUrl()
                            : null;
                    return EntityDTO.builder()
                            .id(post.getId())
                            .thumbnailUrl(thumbnail)
                            .type(EntityType.POST)
                            .contentPreview(review)
                            .build();
                }
                break;
            default:
                return null;
        }
        return null;
    }
}
