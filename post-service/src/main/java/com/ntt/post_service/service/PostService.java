package com.ntt.post_service.service;

import com.ntt.common_lib.dto.FileResponse;
import com.ntt.common_lib.enums.FileOwnerType;
import com.ntt.common_lib.enums.PostAction;
import com.ntt.common_lib.enums.PostPrivacy;
import com.ntt.common_lib.event.PostCreatedEvent;
import com.ntt.common_lib.event.PostDeletedEvent;
import com.ntt.common_lib.event.PostUpdatedEvent;
import com.ntt.common_lib.exception.AppException;
import com.ntt.common_web.exception.CommonErrorCode;
import com.ntt.post_service.dto.PageResponse;
import com.ntt.post_service.dto.request.PostRequest;
import com.ntt.post_service.dto.request.PostUpdateRequest;
import com.ntt.post_service.dto.response.*;
import com.ntt.post_service.enitity.Post;
import com.ntt.post_service.enums.PostStatus;
import com.ntt.post_service.exception.ErrorCode;
import com.ntt.post_service.exception.PostErrorCode;
import com.ntt.post_service.mapper.PostMapper;
import com.ntt.post_service.repository.CommentRepository;
import com.ntt.post_service.repository.PostRepository;
import com.ntt.post_service.repository.httpclient.FileClient;
import com.ntt.post_service.repository.httpclient.ProfileClient;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class PostService {
    PostRepository postRepository;
    PostMapper postMapper;
    ProfileClient profileClient;
    DateTimeFormatter dateTimeFormatter;
    FileClient fileClient;
    KafkaTemplate<String, Object> kafkaTemplate;
    LikeService likeService;
    CommentRepository commentRepository;
    RedisTemplate<String, Object> redisTemplate;

    public PostResponse createPost(PostRequest request) {

        String userId = getCurrentUserId();
        Post post = Post.builder()
                .userId(userId)
                .content(request.getContent())
                .createDate(Instant.now())
                .modifiedDate(Instant.now())
                .privacy(request.getPrivacy() != null ? request.getPrivacy() : PostPrivacy.PUBLIC)
                .build();
        post = postRepository.save(post);

        List<FileResponse> postImages = new ArrayList<>();
        if (request.getFiles() != null) {
            postImages = fileClient.uploadMedia(request.getFiles(), FileOwnerType.POST, post.getId()).getResult();
        }

        PostCreatedEvent event = PostCreatedEvent.builder()
                .postId(post.getId())
                .userId(userId)
                .content(request.getContent())
                .createdAt(post.getCreateDate())
                .privacy(request.getPrivacy())
                .files(postImages)
                .build();

        kafkaTemplate.send("post-created", event);

        var response = postMapper.ToPostResponse(post);
        response.setFiles(postImages);
        response.setLiked(false);
        response.setLikeCount(0L);
        response.setSaved(false);
        return response;
    }

    public PageResponse<PostResponse> getMyPosts(int page, int size) {
        String userId = getCurrentUserId();
        UserProfileResponse userProfile = null;

        try {
            userProfile = profileClient.getProfile(userId).getResult();
        } catch (Exception e) {
            log.error("Error fetching user profile: {}", e.getMessage());
        }
        Sort sort = Sort.by("createDate").descending();
        Pageable pageable = PageRequest.of(page - 1, size, sort);
        var pageData = postRepository.findAllByUserIdAndStatusNot(userId, PostStatus.DELETED, pageable);

        String userName = userProfile != null ? userProfile.getUsername() : null;

        var postList = pageData.stream().map(post -> {
            var postResponse = postMapper.ToPostResponse(post);
            postResponse.setCreated(dateTimeFormatter.format(post.getCreateDate()));
            postResponse.setUsername(userName);

            postResponse.setLikeCount(getLikeCountFromRedis(post.getId()));
            postResponse.setLiked(isUserLikedFromRedis(post.getId(), userId));
            return postResponse;
        }).toList();

        return PageResponse.<PostResponse>builder()
                .currentPage(page)
                .pageSize(pageData.getSize())
                .totalElements(pageData.getTotalElements())
                .totalPages(pageData.getTotalPages())
                .data(postList)
                .build();
    }

    @Transactional
    public PostResponse updatePost(PostUpdateRequest request) {
        String userId = getCurrentUserId();
        Post post = postRepository.findById(request.getPostId())
                .orElseThrow(() -> new AppException(PostErrorCode.POST_NOT_FOUND));

        if (!post.getUserId().equals(userId)) {
            throw new AppException(CommonErrorCode.UNAUTHORIZED);
        }
        if (request.getContent() != null) {
            post.setContent(request.getContent());
        }
        if (request.getPrivacy() != null) {
            post.setPrivacy(request.getPrivacy());
        }
        post.setModifiedDate(Instant.now());

        post = postRepository.save(post);

        List<FileResponse> listCurrentFiles = new ArrayList<>();
        try {
            listCurrentFiles = fileClient.getFilesByReferenceId(post.getId(), FileOwnerType.POST).getResult();
        } catch (Exception e) {
            log.error("Failed to fetch existing files for postId={}: {}", post.getId(), e.getMessage());
        }

        List<FileResponse> newUploadedFiles = new ArrayList<>();
        if (request.getFiles() != null && request.getFiles().length > 0) {
            newUploadedFiles = fileClient.uploadMedia(request.getFiles(), FileOwnerType.POST, post.getId()).getResult();
        }

        Set<String> keepUrls = new HashSet<>();
        if (request.getExistingImageUrls() != null) keepUrls.addAll(request.getExistingImageUrls());
        if (request.getExistingVideoUrls() != null) keepUrls.addAll(request.getExistingVideoUrls());

        List<FileResponse> finalUpdateFiles = new ArrayList<>();
        for (FileResponse oldFile : listCurrentFiles) {
            if (keepUrls.contains(oldFile.getUrl())) {
                finalUpdateFiles.add(oldFile);
            } else {
                try {
                    fileClient.deleteFile(oldFile.getFileId());
                } catch (Exception e) {
                    log.error("Failed to delete orphaned file id={}: {}", oldFile.getFileId(), e.getMessage());
                }
            }
        }
        finalUpdateFiles.addAll(newUploadedFiles);

        PostUpdatedEvent updatedEvent = PostUpdatedEvent.builder()
                .postId(post.getId())
                .userId(userId)
                .content(post.getContent())
                .createdAt(post.getCreateDate())
                .privacy(post.getPrivacy())
                .commentCount(post.getCommentCount())
                .files(finalUpdateFiles)
                .build();

        kafkaTemplate.send("post-updated", updatedEvent);

        var response = postMapper.ToPostResponse(post);
        response.setFiles(finalUpdateFiles);
        response.setLikeCount(getLikeCountFromRedis(post.getId()));
        response.setLiked(isUserLikedFromRedis(post.getId(), userId));
        return response;
    }

    @Transactional
    public void deletePost(String postId) {
        String userId = getCurrentUserId();

        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new AppException(PostErrorCode.POST_NOT_FOUND));

        if (!post.getUserId().equals(userId)) {
            throw new AppException(CommonErrorCode.UNAUTHORIZED);
        }

        if (post.getStatus().equals(PostStatus.DELETED)) {
            throw new AppException(PostErrorCode.POST_ALREADY_DELETED);
        }

        post.setStatus(PostStatus.DELETED);
        post.setDeletedAt(Instant.now());
        post.setDeletedBy(userId);
        post.setModifiedDate(Instant.now());

        postRepository.save(post);

        PostDeletedEvent deletedEvent = PostDeletedEvent.builder()
                .postId(post.getId())
                .userId(userId)
                .build();

        kafkaTemplate.send("post-deleted", deletedEvent);
    }

    public PostResponse getPost(String postId) {
        Post post = postRepository.getPostsByIdAndStatusNot(postId, PostStatus.DELETED);
        if (post == null) {
            throw new AppException(PostErrorCode.POST_NOT_FOUND);
        }

        String userId = getCurrentUserId();

        if (post.getPrivacy().equals(PostPrivacy.PRIVATE) && !post.getUserId().equals(userId)) {
            throw new AppException(PostErrorCode.POST_NOT_FOUND);
        }

        List<FileResponse> postImages = new ArrayList<>();
        try {
            postImages = fileClient.getFilesByReferenceId(postId, FileOwnerType.POST).getResult();
        } catch (Exception e) {
            log.error("Failed to fetch files for postId={}: {}", postId, e.getMessage());
        }

        boolean isOwner = post.getUserId().equals(userId);
        boolean isLiked = isUserLikedFromRedis(postId, userId);
        List<PostAction> actions = availableActions(isOwner);

        PostResponse postResponse = postMapper.ToPostResponse(post);
        postResponse.setActions(actions);
        postResponse.setLiked(isLiked);
        postResponse.setLikeCount(getLikeCountFromRedis(postId));
        postResponse.setSaved(false);
        postResponse.setFiles(postImages);
        return postResponse;
    }

    @Transactional
    public PostProfilePageResponse<PostProfileResponse> getPostsByUsername(String username, Double checkpoint,
                                                                           int size) {
        UserProfileResponse userProfile;
        try {
            userProfile = profileClient.getProfileByUsername(username).getResult();
            if (userProfile == null || userProfile.getUserId() == null) {
                throw new AppException(PostErrorCode.PROFILE_NOT_FOUND);
            }
        } catch (Exception e) {
            log.error("Error fetching user profile for username={}: {}", username, e.getMessage());
            throw new AppException(PostErrorCode.PROFILE_NOT_FOUND);
        }

        String targetUserId = userProfile.getUserId();
        String currentUserId = getCurrentUserId();

        boolean isOwner = targetUserId.equals(currentUserId);

        List<Post> posts;
        if (isOwner) {
            if (checkpoint == null) {
                posts = postRepository.findByUserIdAndStatusNotOrderByCreateDateDesc(
                        targetUserId, PostStatus.DELETED, PageRequest.of(0, size + 1)
                );
            } else {
                Instant checkpointInstant = Instant.ofEpochMilli(checkpoint.longValue());
                posts = postRepository.findByUserIdAndStatusNotAndCreateDateLessThanOrderByCreateDateDesc(
                        targetUserId, PostStatus.DELETED, checkpointInstant, PageRequest.of(0, size + 1)
                );
            }
        } else {
            if (checkpoint == null) {
                posts = postRepository.findByUserIdAndPrivacyAndStatusNotOrderByCreateDateDesc(
                        targetUserId, PostPrivacy.PUBLIC, PostStatus.DELETED, PageRequest.of(0, size + 1)
                );
            } else {
                Instant checkpointInstant = Instant.ofEpochMilli(checkpoint.longValue());
                posts = postRepository.findByUserIdAndPrivacyAndStatusNotAndCreateDateLessThanOrderByCreateDateDesc(
                        targetUserId, PostPrivacy.PUBLIC, PostStatus.DELETED, checkpointInstant, PageRequest.of(0, size + 1)
                );
            }
        }

        boolean hasNext = false;
        Double nextCheckpoint = null;
        if(posts.size()>size)
        {
            hasNext = true;
            posts.remove(posts.size() - 1);
        }
        if (!posts.isEmpty()) {
            Post lastPost = posts.get(posts.size() - 1);
            if (lastPost.getCreateDate() != null) {
                nextCheckpoint = (double) lastPost.getCreateDate().toEpochMilli();
            }
        }

        List<PostProfileResponse> postResponses = posts.stream().map(post -> {
            List<FileResponse> postFiles = new ArrayList<>();
            try {
                postFiles = fileClient.getFilesByReferenceId(post.getId(), FileOwnerType.POST).getResult();
            } catch (Exception e) {
                log.error("Failed to fetch files for postId={}: {}", post.getId(), e.getMessage());
            }

            boolean isLiked = isUserLikedFromRedis(post.getId(), currentUserId);
            Long likeCount = getLikeCountFromRedis(post.getId());
            Long commentCount = post.getCommentCount();
            List<PostAction> actions = availableActions(isOwner);

            return PostProfileResponse.builder()
                    .postId(post.getId())
                    .userId(targetUserId)
                    .username(userProfile.getUsername())
                    .avatarUrl(userProfile.getAvatarUrl())
                    .content(post.getContent())
                    .createdAt(post.getCreateDate())
                    .postPrivacy(post.getPrivacy())
                    .liked(isLiked)
                    .likeCount(likeCount)
                    .saved(false)
                    .isRead(false)
                    .isMine(isOwner)
                    .files(postFiles)
                    .actions(actions)
                    .commentCount(commentCount)
                    .build();
        }).toList();

        return PostProfilePageResponse.<PostProfileResponse>builder()
                .hasNext(hasNext)
                .nextCheckpoint(nextCheckpoint)
                .data(postResponses)
                .build();
    }

    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<PostResponse> getPostsForAdmin(int page, int size, boolean includeDeleted) {
        Pageable pageable = PageRequest.of(Math.max(page - 1, 0), size, Sort.by("createDate").descending());
        var pageData = includeDeleted
                ? postRepository.findAllByOrderByCreateDateDesc(pageable)
                : postRepository.findAllByStatusNot(PostStatus.DELETED, pageable);

        var postList = pageData.stream().map(postMapper::ToPostResponse).toList();

        return PageResponse.<PostResponse>builder()
                .currentPage(page)
                .pageSize(pageData.getSize())
                .totalElements(pageData.getTotalElements())
                .totalPages(pageData.getTotalPages())
                .data(postList)
                .build();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public PostResponse softDeletePost(String postId) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new AppException(PostErrorCode.POST_NOT_FOUND));

        if (post.getStatus().equals(PostStatus.DELETED)) {
            throw new AppException(PostErrorCode.POST_ALREADY_DELETED);
        }

        String adminId = SecurityContextHolder.getContext().getAuthentication().getName();
        post.setStatus(PostStatus.DELETED);
        post.setDeletedAt(Instant.now());
        post.setDeletedBy(adminId);
        post.setModifiedDate(Instant.now());
        return postMapper.ToPostResponse(postRepository.save(post));
    }

    @PreAuthorize("hasRole('ADMIN')")
    public PostStatsResponse getPostStats() {
        long deleted = postRepository.countByStatus(PostStatus.DELETED);
        long active = postRepository.countByStatusNot(PostStatus.DELETED);
        return PostStatsResponse.builder()
                .totalPosts(deleted + active)
                .activePosts(active)
                .deletedPosts(deleted)
                .build();
    }

    private String getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication.getName();
    }

    private List<PostAction> availableActions(boolean isOwner) {
        List<PostAction> actions = new ArrayList<>();
        if (isOwner) {
            actions.add(PostAction.EDIT);
            actions.add(PostAction.DELETE);
            actions.add(PostAction.HIDE);
        } else {
            actions.add(PostAction.REPORT);
            actions.add(PostAction.SAVE);
        }
        actions.add(PostAction.SHARE);

        return actions;
    }

    private Long getLikeCountFromRedis(String postId) {
        return likeService.getLikeCount(postId);
    }

    private boolean isUserLikedFromRedis(String postId, String userId) {
        return likeService.hasUserLiked(postId, userId);
    }
}
