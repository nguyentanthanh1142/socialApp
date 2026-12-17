package com.ntt.post_service.service;

import com.ntt.common_lib.dto.ApiResponse;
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
import com.ntt.post_service.dto.response.PostProfilePageResponse;
import com.ntt.post_service.dto.response.PostProfileResponse;
import com.ntt.post_service.dto.response.PostResponse;
import com.ntt.post_service.dto.response.PostStatsResponse;
import com.ntt.post_service.dto.response.UserProfileResponse;
import com.ntt.post_service.enitity.Post;
import com.ntt.post_service.enums.PostStatus;
import com.ntt.post_service.exception.PostErrorCode;
import com.ntt.post_service.mapper.PostMapper;
import com.ntt.post_service.repository.CommentRepository;
import com.ntt.post_service.repository.PostRepository;
import com.ntt.post_service.repository.httpclient.FileClient;
import com.ntt.post_service.repository.httpclient.ProfileClient;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {

    private static final String CURRENT_USER_ID = "test-user-id";
    private static final String OTHER_USER_ID = "other-user-id";
    private static final String POST_ID = "post-id";
    private static final String POST_CONTENT = "Test content";

    @InjectMocks
    private PostService postService;

    @Mock
    private PostRepository postRepository;

    @Mock
    private PostMapper postMapper;

    @Mock
    private ProfileClient profileClient;

    @Mock
    private DateTimeFormatter dateTimeFormatter;

    @Mock
    private FileClient fileClient;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private LikeService likeService;

    @Mock
    private CommentRepository commentRepository;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Captor
    private ArgumentCaptor<PostCreatedEvent> createdEventCaptor;

    @Captor
    private ArgumentCaptor<PostUpdatedEvent> updatedEventCaptor;

    @Captor
    private ArgumentCaptor<PostDeletedEvent> deletedEventCaptor;

    @BeforeEach
    void setUp() {
        Authentication authentication = mock(Authentication.class);
        lenient().when(authentication.getName()).thenReturn(CURRENT_USER_ID);

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication);
        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Tạo bài viết thành công khi request hợp lệ và có đính kèm media")
    void createPost_validRequestWithFiles_createsPostAndPublishesEvent() {
        // Given
        MultipartFile[] files = new MultipartFile[]{mock(MultipartFile.class)};
        PostRequest request = PostRequest.builder()
                .content(POST_CONTENT)
                .privacy(PostPrivacy.PUBLIC)
                .files(files)
                .build();

        Post savedPost = buildPost(POST_ID, CURRENT_USER_ID, POST_CONTENT, PostPrivacy.PUBLIC, null);
        List<FileResponse> uploadedFiles = List.of(buildFileResponse("file-1", "http://example.com/1.jpg"));
        PostResponse mappedResponse = PostResponse.builder()
                .id(POST_ID)
                .content(POST_CONTENT)
                .privacy(PostPrivacy.PUBLIC)
                .build();

        when(postRepository.save(any(Post.class))).thenReturn(savedPost);
        when(fileClient.uploadMedia(files, FileOwnerType.POST, POST_ID))
                .thenReturn(ApiResponse.<List<FileResponse>>builder().result(uploadedFiles).build());
        when(postMapper.ToPostResponse(savedPost)).thenReturn(mappedResponse);

        // When
        PostResponse response = postService.createPost(request);

        // Then
        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(POST_ID);
        assertThat(response.getFiles()).hasSize(1);
        assertThat(response.isLiked()).isFalse();
        assertThat(response.getLikeCount()).isZero();
        assertThat(response.isSaved()).isFalse();

        verify(kafkaTemplate).send(eq("post-created"), createdEventCaptor.capture());
        PostCreatedEvent event = createdEventCaptor.getValue();
        assertThat(event.getPostId()).isEqualTo(POST_ID);
        assertThat(event.getUserId()).isEqualTo(CURRENT_USER_ID);
        assertThat(event.getFiles()).hasSize(1);
    }

    @Test
    @DisplayName("Lấy danh sách bài viết của bản thân phân trang thành công")
    void getMyPosts_validPageAndSize_returnsPagedPosts() {
        // Given
        Post post = buildPost(POST_ID, CURRENT_USER_ID, POST_CONTENT, PostPrivacy.PUBLIC, null);
        Page<Post> page = new PageImpl<>(List.of(post));
        UserProfileResponse profile = UserProfileResponse.builder()
                .userId(CURRENT_USER_ID)
                .username("thanhnguyen")
                .build();
        PostResponse mappedResponse = PostResponse.builder()
                .id(POST_ID)
                .content(POST_CONTENT)
                .build();

        when(profileClient.getProfile(CURRENT_USER_ID))
                .thenReturn(ApiResponse.<UserProfileResponse>builder().result(profile).build());
        when(postRepository.findAllByUserIdAndStatusNot(eq(CURRENT_USER_ID), eq(PostStatus.DELETED), any(Pageable.class)))
                .thenReturn(page);
        when(postMapper.ToPostResponse(post)).thenReturn(mappedResponse);
        when(dateTimeFormatter.format(post.getCreateDate())).thenReturn("vừa xong");
        when(likeService.getLikeCount(POST_ID)).thenReturn(12L);
        when(likeService.hasUserLiked(POST_ID, CURRENT_USER_ID)).thenReturn(true);

        // When
        PageResponse<PostResponse> result = postService.getMyPosts(1, 10);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.getCurrentPage()).isEqualTo(1);
        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getData()).hasSize(1);
        assertThat(result.getData().getFirst().getUsername()).isEqualTo("thanhnguyen");
        assertThat(result.getData().getFirst().getLikeCount()).isEqualTo(12L);
        assertThat(result.getData().getFirst().isLiked()).isTrue();
    }

    @Test
    @DisplayName("Cập nhật bài viết thành công và xóa file cũ không còn giữ lại")
    void updatePost_ownerValidRequest_updatesPostAndRemovesUnkeptFiles() {
        // Given
        Post existingPost = buildPost(POST_ID, CURRENT_USER_ID, "Old content", PostPrivacy.PUBLIC, null);
        FileResponse keptFile = buildFileResponse("file-keep", "http://example.com/keep.jpg");
        FileResponse removedFile = buildFileResponse("file-remove", "http://example.com/remove.jpg");

        PostUpdateRequest request = PostUpdateRequest.builder()
                .postId(POST_ID)
                .content("Updated content")
                .privacy(PostPrivacy.PUBLIC)
                .existingImageUrls(List.of("http://example.com/keep.jpg"))
                .build();

        PostResponse mappedResponse = PostResponse.builder()
                .id(POST_ID)
                .content("Updated content")
                .build();

        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(existingPost));
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(fileClient.getFilesByReferenceId(POST_ID, FileOwnerType.POST))
                .thenReturn(ApiResponse.<List<FileResponse>>builder().result(List.of(keptFile, removedFile)).build());
        when(postMapper.ToPostResponse(any(Post.class))).thenReturn(mappedResponse);
        when(likeService.getLikeCount(POST_ID)).thenReturn(3L);
        when(likeService.hasUserLiked(POST_ID, CURRENT_USER_ID)).thenReturn(false);

        // When
        PostResponse response = postService.updatePost(request);

        // Then
        assertThat(response).isNotNull();
        assertThat(response.getContent()).isEqualTo("Updated content");
        assertThat(response.getFiles()).extracting(FileResponse::getFileId).containsExactly("file-keep");
        verify(fileClient).deleteFile("file-remove");
        verify(fileClient, never()).deleteFile("file-keep");
        verify(kafkaTemplate).send(eq("post-updated"), updatedEventCaptor.capture());
        assertThat(updatedEventCaptor.getValue().getPostId()).isEqualTo(POST_ID);
    }

    @Test
    @DisplayName("Ném UNAUTHORIZED khi cập nhật bài viết không thuộc về người dùng hiện tại")
    void updatePost_notOwner_throwsUnauthorized() {
        // Given
        Post otherUserPost = buildPost(POST_ID, OTHER_USER_ID, POST_CONTENT, PostPrivacy.PUBLIC, null);
        PostUpdateRequest request = PostUpdateRequest.builder()
                .postId(POST_ID)
                .content("Hack content")
                .build();
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(otherUserPost));

        // When & Then
        assertThatThrownBy(() -> postService.updatePost(request))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.UNAUTHORIZED);

        verify(postRepository, never()).save(any());
        verify(kafkaTemplate, never()).send(any(), any());
    }

    @Test
    @DisplayName("Xóa mềm bài viết thành công và phát sự kiện post-deleted")
    void deletePost_ownerActivePost_marksDeletedAndPublishesEvent() {
        // Given
        Post post = buildPost(POST_ID, CURRENT_USER_ID, POST_CONTENT, PostPrivacy.PUBLIC, PostStatus.PUBLISHED);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        postService.deletePost(POST_ID);

        // Then
        assertThat(post.getStatus()).isEqualTo(PostStatus.DELETED);
        assertThat(post.getDeletedBy()).isEqualTo(CURRENT_USER_ID);
        assertThat(post.getDeletedAt()).isNotNull();
        verify(kafkaTemplate).send(eq("post-deleted"), deletedEventCaptor.capture());
        assertThat(deletedEventCaptor.getValue().getPostId()).isEqualTo(POST_ID);
    }

    @Test
    @DisplayName("Ném POST_ALREADY_DELETED khi xóa bài viết đã bị xóa trước đó")
    void deletePost_alreadyDeleted_throwsPostAlreadyDeleted() {
        // Given
        Post deletedPost = buildPost(POST_ID, CURRENT_USER_ID, POST_CONTENT, PostPrivacy.PUBLIC, PostStatus.DELETED);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(deletedPost));

        // When & Then
        assertThatThrownBy(() -> postService.deletePost(POST_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(PostErrorCode.POST_ALREADY_DELETED);

        verify(postRepository, never()).save(any());
        verify(kafkaTemplate, never()).send(any(), any());
    }

    @Test
    @DisplayName("Ném POST_NOT_FOUND khi xem bài viết PRIVATE của người khác")
    void getPost_privatePostByOtherUser_throwsPostNotFound() {
        // Given
        Post privatePost = buildPost(POST_ID, OTHER_USER_ID, POST_CONTENT, PostPrivacy.PRIVATE, null);
        when(postRepository.getPostsByIdAndStatusNot(POST_ID, PostStatus.DELETED)).thenReturn(privatePost);

        // When & Then
        assertThatThrownBy(() -> postService.getPost(POST_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(PostErrorCode.POST_NOT_FOUND);
    }

    @Test
    @DisplayName("Trả về danh sách bài viết theo username và tính nextCheckpoint khi còn trang sau")
    void getPostsByUsername_hasMorePosts_returnsDataAndNextCheckpoint() {
        // Given
        String targetUsername = "targetuser";
        Instant t1 = Instant.ofEpochMilli(2000L);
        Instant t2 = Instant.ofEpochMilli(1000L);
        Instant t3 = Instant.ofEpochMilli(500L);

        UserProfileResponse profile = UserProfileResponse.builder()
                .userId(OTHER_USER_ID)
                .username(targetUsername)
                .avatarUrl("http://example.com/avatar.jpg")
                .build();

        Post p1 = buildPost("p1", OTHER_USER_ID, "Post 1", PostPrivacy.PUBLIC, null);
        p1.setCreateDate(t1);
        Post p2 = buildPost("p2", OTHER_USER_ID, "Post 2", PostPrivacy.PUBLIC, null);
        p2.setCreateDate(t2);
        Post p3 = buildPost("p3", OTHER_USER_ID, "Post 3", PostPrivacy.PUBLIC, null);
        p3.setCreateDate(t3);

        when(profileClient.getProfileByUsername(targetUsername))
                .thenReturn(ApiResponse.<UserProfileResponse>builder().result(profile).build());
        when(postRepository.findByUserIdAndPrivacyAndStatusNotOrderByCreateDateDesc(
                eq(OTHER_USER_ID), eq(PostPrivacy.PUBLIC), eq(PostStatus.DELETED), any(Pageable.class)))
                .thenReturn(new ArrayList<>(List.of(p1, p2, p3)));
        when(fileClient.getFilesByReferenceId(any(), eq(FileOwnerType.POST)))
                .thenReturn(ApiResponse.<List<FileResponse>>builder().result(List.of()).build());
        when(likeService.getLikeCount(any())).thenReturn(0L);
        when(likeService.hasUserLiked(any(), eq(CURRENT_USER_ID))).thenReturn(false);

        // When
        PostProfilePageResponse<PostProfileResponse> result = postService.getPostsByUsername(targetUsername, null, 2);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.isHasNext()).isTrue();
        assertThat(result.getNextCheckpoint()).isEqualTo(1000.0);
        assertThat(result.getData()).hasSize(2);
        assertThat(result.getData().getFirst().getActions())
                .containsExactly(PostAction.REPORT, PostAction.SAVE, PostAction.SHARE);
    }

    @Test
    @DisplayName("Trả về thống kê tổng số bài viết active và deleted cho admin")
    void getPostStats_validCounts_returnsAggregatedStats() {
        // Given
        when(postRepository.countByStatus(PostStatus.DELETED)).thenReturn(4L);
        when(postRepository.countByStatusNot(PostStatus.DELETED)).thenReturn(16L);

        // When
        PostStatsResponse stats = postService.getPostStats();

        // Then
        assertThat(stats).isNotNull();
        assertThat(stats.getTotalPosts()).isEqualTo(20L);
        assertThat(stats.getActivePosts()).isEqualTo(16L);
        assertThat(stats.getDeletedPosts()).isEqualTo(4L);
    }

    private Post buildPost(String id, String userId, String content, PostPrivacy privacy, PostStatus status) {
        return Post.builder()
                .id(id)
                .userId(userId)
                .content(content)
                .status(status)
                .privacy(privacy)
                .commentCount(0L)
                .createDate(Instant.now())
                .modifiedDate(Instant.now())
                .build();
    }

    private FileResponse buildFileResponse(String fileId, String url) {
        return FileResponse.builder()
                .fileId(fileId)
                .url(url)
                .build();
    }
}