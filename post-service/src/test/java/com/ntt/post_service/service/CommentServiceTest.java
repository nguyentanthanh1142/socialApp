package com.ntt.post_service.service;

import com.ntt.common_lib.exception.AppException;
import com.ntt.post_service.dto.request.CommentCreationRequest;
import com.ntt.post_service.dto.response.CommentResponse;
import com.ntt.post_service.enitity.Comment;
import com.ntt.post_service.exception.PostErrorCode;
import com.ntt.post_service.mapper.CommentMapper;
import com.ntt.post_service.repository.CommentRepository;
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
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    private static final String CURRENT_USER_ID = "testUser";
    private static final String POST_ID = "post123";
    private static final String COMMENT_ID = "comment123";
    private static final String COMMENT_CONTENT = "This is a comment";

    @Mock
    private CommentRepository commentRepository;

    @Mock
    private CommentMapper commentMapper;

    @Mock
    private MongoTemplate mongoTemplate;

    @InjectMocks
    private CommentService commentService;

    @Captor
    private ArgumentCaptor<Comment> commentCaptor;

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
    @DisplayName("Tạo bình luận thành công khi request hợp lệ")
    void createComment_validRequest_returnsCommentResponse() {
        // Given
        CommentCreationRequest request = buildCommentRequest(POST_ID, COMMENT_CONTENT, null);
        Comment savedComment = buildComment(COMMENT_ID, POST_ID, CURRENT_USER_ID, COMMENT_CONTENT);
        CommentResponse mappedResponse = CommentResponse.builder()
                .id(COMMENT_ID)
                .postId(POST_ID)
                .content(COMMENT_CONTENT)
                .build();

        when(commentRepository.save(any(Comment.class))).thenReturn(savedComment);
        when(commentMapper.toCommentResponse(any(Comment.class))).thenReturn(mappedResponse);

        // When
        CommentResponse response = commentService.createComment(request);

        // Then
        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(COMMENT_ID);
        assertThat(response.getPostId()).isEqualTo(POST_ID);
        assertThat(response.getContent()).isEqualTo(COMMENT_CONTENT);

        verify(commentRepository).save(commentCaptor.capture());
        Comment captured = commentCaptor.getValue();
        assertThat(captured.getPostId()).isEqualTo(POST_ID);
        assertThat(captured.getUserId()).isEqualTo(CURRENT_USER_ID);
        assertThat(captured.getContent()).isEqualTo(COMMENT_CONTENT);
    }

    @Test
    @DisplayName("Ném AppException INVALID_FILE_FORMAT khi định dạng file đính kèm không hợp lệ")
    void createComment_invalidFileFormat_throwsException() {
        // Given
        MultipartFile file = mock(MultipartFile.class);
        when(file.getContentType()).thenReturn("application/pdf");
        CommentCreationRequest request = buildCommentRequest(POST_ID, COMMENT_CONTENT, file);

        // When
        var thrown = assertThatThrownBy(() -> commentService.createComment(request));

        // Then
        thrown.isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(PostErrorCode.INVALID_FILE_FORMAT);
        verify(commentRepository, never()).save(any(Comment.class));
        verify(commentMapper, never()).toCommentResponse(any(Comment.class));
    }

    @Test
    @DisplayName("Xóa bình luận thành công khi commentId tồn tại")
    void deleteComment_validCommentId_deletesComment() {
        // Given
        Comment comment = buildComment(COMMENT_ID, POST_ID, CURRENT_USER_ID, COMMENT_CONTENT);
        when(commentRepository.findById(COMMENT_ID)).thenReturn(Optional.of(comment));

        // When
        commentService.deleteComment(COMMENT_ID);

        // Then
        verify(commentRepository).delete(comment);
    }

    @Test
    @DisplayName("Ném AppException COMMENT_NOT_FOUND khi không tìm thấy bình luận")
    void deleteComment_commentNotFound_throwsException() {
        // Given
        String invalidCommentId = "invalidCommentId";
        when(commentRepository.findById(invalidCommentId)).thenReturn(Optional.empty());

        // When
        var thrown = assertThatThrownBy(() -> commentService.deleteComment(invalidCommentId));

        // Then
        thrown.isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(PostErrorCode.COMMENT_NOT_FOUND);
        verify(commentRepository, never()).delete(any(Comment.class));
    }

    private CommentCreationRequest buildCommentRequest(String postId, String content, MultipartFile file) {
        CommentCreationRequest request = new CommentCreationRequest();
        request.setPostId(postId);
        request.setContent(content);
        request.setFile(file);
        return request;
    }

    private Comment buildComment(String id, String postId, String userId, String content) {
        return Comment.builder()
                .id(id)
                .postId(postId)
                .userId(userId)
                .content(content)
                .createDate(Instant.now())
                .build();
    }
}