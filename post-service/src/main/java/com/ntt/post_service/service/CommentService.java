package com.ntt.post_service.service;

import com.ntt.common_lib.enums.FileOwnerType;
import com.ntt.common_lib.event.PostUpdatedEvent;
import com.ntt.common_lib.exception.AppException;
import com.ntt.common_web.exception.CommonErrorCode;
import com.ntt.post_service.dto.request.CommentCreationRequest;
import com.ntt.post_service.dto.request.CommentUpdateRequest;
import com.ntt.post_service.dto.response.CommentResponse;
import com.ntt.post_service.enitity.Comment;
import com.ntt.post_service.enitity.Post;
import com.ntt.post_service.enums.MediaType;
import com.ntt.post_service.exception.PostErrorCode;
import com.ntt.post_service.repository.CommentRepository;
import com.ntt.post_service.mapper.CommentMapper;
import com.ntt.post_service.repository.httpclient.FileClient;
import com.ntt.post_service.repository.httpclient.ProfileClient;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class CommentService {

    CommentRepository commentRepository;
    CommentMapper commentMapper;
    FileClient fileClient;
    ProfileClient profileClient;
    MongoTemplate mongoTemplate;
    KafkaTemplate<String, Object> kafkaTemplate;

    public CommentResponse createComment(CommentCreationRequest request) {
        String currentUserId = getCurrentUserId();

        String mediaUrl = null;
        MediaType mediaType = null;

        MultipartFile file = request.getFile();
        if (file != null && !file.isEmpty()) {
            String contentType = file.getContentType();
            if (contentType != null) {
                if (contentType.startsWith("image")) {
                    mediaType = MediaType.IMAGE;
                } else if (contentType.startsWith("video")) {
                    mediaType = MediaType.VIDEO;
                    if (file.getSize() > 25L * 1024 * 1024) {
                        throw new AppException(PostErrorCode.VIDEO_TOO_LARGE);
                    }
                } else {
                    throw new AppException(PostErrorCode.INVALID_FILE_FORMAT);
                }
            }
            MultipartFile[] fileArray = new MultipartFile[]{file};

            try {
                var response = fileClient.uploadMedia(fileArray, FileOwnerType.COMMENT, null);

                if (response != null && response.getResult() != null && !response.getResult().isEmpty()) {
                    mediaUrl = response.getResult().get(0).getUrl();
                }
            } catch (Exception e) {
                log.error("Failed to upload comment media: {}", e.getMessage());
                throw new AppException(CommonErrorCode.UNCATEGORIZED_EXCEPTION);
            }
        }

        Comment comment = Comment.builder()
                .postId(request.getPostId())
                .userId(currentUserId)
                .content(request.getContent())
                .parentId(request.getParentId())
                .mediaUrl(mediaUrl)
                .mediaType(mediaType)
                .createDate(Instant.now())
                .build();

        commentRepository.save(comment);

        try {
            FindAndModifyOptions options = new FindAndModifyOptions().returnNew(true);
            Post updatedPost = mongoTemplate.findAndModify(
                    org.springframework.data.mongodb.core.query.Query.query(Criteria.where("id").is(request.getPostId())),
                    new Update().inc("commentCount", 1), // Tăng 1 khi thêm comment
                    options,
                    Post.class
            );

            if (updatedPost != null) {
                PostUpdatedEvent event = PostUpdatedEvent.builder()
                        .postId(updatedPost.getId())
                        .userId(updatedPost.getUserId())
                        .content(updatedPost.getContent())
                        .createdAt(updatedPost.getCreateDate())
                        .privacy(updatedPost.getPrivacy())
                        .commentCount(updatedPost.getCommentCount())
                        .build();

                kafkaTemplate.send("post-updated", event);
            }
        } catch (Exception e) {
            log.error("Failed to increment commentCount or publish event for postId={}: {}", request.getPostId(), e.getMessage());
        }

        return enrichCommentResponse(comment);
    }

    public List<CommentResponse> getCommentsByPostId(String postId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createDate").descending());
        Page<Comment> commentPage = commentRepository.findByPostIdAndParentIdIsNull(postId, pageable);

        return commentPage.getContent().stream()
                .map(this::enrichCommentResponse)
                .collect(Collectors.toList());
    }

    public List<CommentResponse> getRepliesByCommentId(String commentId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createDate").ascending());
        Page<Comment> replyPage = commentRepository.findByParentId(commentId, pageable);

        return replyPage.getContent().stream()
                .map(this::enrichCommentResponse)
                .collect(Collectors.toList());
    }

    public CommentResponse updateComment(String commentId, CommentUpdateRequest request) {
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new AppException(PostErrorCode.COMMENT_NOT_FOUND));

        String currentUserId = getCurrentUserId();
        if (!comment.getUserId().equals(currentUserId)) {
            throw new AppException(CommonErrorCode.UNAUTHORIZED);
        }

        comment.setContent(request.getContent());
        comment.setModifiedDate(Instant.now());

        commentRepository.save(comment);

        return enrichCommentResponse(comment);
    }

    public void deleteComment(String commentId) {
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new AppException(PostErrorCode.COMMENT_NOT_FOUND));

        String currentUserId = getCurrentUserId();
        if (!comment.getUserId().equals(currentUserId)) {
            throw new AppException(CommonErrorCode.UNAUTHORIZED);
        }

        commentRepository.delete(comment);

        try {
            FindAndModifyOptions options = new FindAndModifyOptions().returnNew(true);
            Post updatedPost = mongoTemplate.findAndModify(
                    org.springframework.data.mongodb.core.query.Query.query(Criteria.where("id").is(comment.getPostId())),
                    new Update().inc("commentCount", -1),
                    options,
                    Post.class
            );

            if (updatedPost != null) {
                PostUpdatedEvent event = PostUpdatedEvent.builder()
                        .postId(updatedPost.getId())
                        .userId(updatedPost.getUserId())
                        .content(updatedPost.getContent())
                        .createdAt(updatedPost.getCreateDate())
                        .privacy(updatedPost.getPrivacy())
                        .commentCount(updatedPost.getCommentCount())
                        .build();

                kafkaTemplate.send("post-updated", event);
            }
        } catch (Exception e) {
            log.error("Failed to decrement commentCount or publish event for postId={}: {}", comment.getPostId(), e.getMessage());
        }
    }

    public void toggleLikeComment(String commentId) {
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new AppException(PostErrorCode.COMMENT_NOT_FOUND));

        String currentUserId = getCurrentUserId();

        if (comment.getLikes().contains(currentUserId)) {
            comment.getLikes().remove(currentUserId);
            comment.setLikeCount(comment.getLikeCount() - 1);
        } else {
            comment.getLikes().add(currentUserId);
            comment.setLikeCount(comment.getLikeCount() + 1);
        }

        commentRepository.save(comment);
    }

    private String getCurrentUserId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null ? authentication.getName() : null;
    }

    private CommentResponse enrichCommentResponse(Comment comment) {
        CommentResponse response = commentMapper.toCommentResponse(comment);

        try {
            var userProfile = profileClient.getProfile(comment.getUserId());
            if (userProfile != null && userProfile.getResult() != null) {
                var profile = userProfile.getResult();
                String fullName = String.join(" ",
                        profile.getFirstName() != null ? profile.getFirstName() : "",
                        profile.getLastName() != null ? profile.getLastName() : "").trim();
                response.setDisplayName(fullName.isEmpty() ? profile.getUsername() : fullName);
                response.setUsername(profile.getUsername());
                response.setUserAvatar(profile.getAvatarUrl());
            }
        } catch (Exception e) {
            log.error("Failed to fetch user profile for userId: {}", comment.getUserId());
        }

        if (comment.getParentId() == null) {
            long replyCount = commentRepository.countByParentId(comment.getId());
            response.setReplyCount(replyCount);
        }

        return response;
    }
}