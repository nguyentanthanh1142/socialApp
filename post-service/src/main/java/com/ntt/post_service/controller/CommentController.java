package com.ntt.post_service.controller;

import com.ntt.common_lib.dto.ApiResponse;
import com.ntt.post_service.dto.request.CommentCreationRequest;
import com.ntt.post_service.dto.request.CommentUpdateRequest;
import com.ntt.post_service.dto.response.CommentResponse;
import com.ntt.post_service.service.CommentService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@RequestMapping("/comments") // Gom chung tiền tố /comments nếu bạn muốn quản lý tập trung ở đây
public class CommentController {

    CommentService commentService;

    @GetMapping({"/posts/{postId}", "/post/{postId}"})
    ApiResponse<List<CommentResponse>> getCommentsByPost(
            @PathVariable String postId,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "10") int size
    ) {
        return ApiResponse.<List<CommentResponse>>builder()
                .result(commentService.getCommentsByPostId(postId, page, size))
                .build();
    }

    @GetMapping("/{commentId}/replies")
    ApiResponse<List<CommentResponse>> getReplies(
            @PathVariable String commentId,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "10") int size
    ) {
        return ApiResponse.<List<CommentResponse>>builder()
                .result(commentService.getRepliesByCommentId(commentId, page, size))
                .build();
    }

    @PostMapping
    ApiResponse<CommentResponse> createComment(@ModelAttribute CommentCreationRequest request) {
        return ApiResponse.<CommentResponse>builder()
                .result(commentService.createComment(request))
                .build();
    }

    @PutMapping("/{commentId}")
    ApiResponse<CommentResponse> updateComment(
            @PathVariable String commentId,
            @RequestBody CommentUpdateRequest request
    ) {
        return ApiResponse.<CommentResponse>builder()
                .result(commentService.updateComment(commentId, request))
                .build();
    }

    @DeleteMapping("/{commentId}")
    ApiResponse<String> deleteComment(@PathVariable String commentId) {
        commentService.deleteComment(commentId);
        return ApiResponse.<String>builder()
                .result("Comment has been deleted successfully")
                .build();
    }

    @PostMapping("/{commentId}/like")
    ApiResponse<Void> toggleLikeComment(@PathVariable String commentId) {
        commentService.toggleLikeComment(commentId);
        return ApiResponse.<Void>builder().build();
    }
}