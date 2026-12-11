package com.ntt.post_service.exception;

import com.ntt.common_lib.exception.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PostErrorCode implements BaseErrorCode {
    POST_NOT_FOUND(80400, "Post not found", HttpStatus.NOT_FOUND.value()),
    POST_ALREADY_DELETED(80401, "Post is already deleted", HttpStatus.BAD_REQUEST.value()),
    POST_ACCESS_DENIED(80402, "Access denied to this post content", HttpStatus.FORBIDDEN.value()),
    PROFILE_NOT_FOUND(80403, "User profile not found", HttpStatus.NOT_FOUND.value()),

    INVALID_FILE_FORMAT(80500, "Invalid file format. Only images and short videos are allowed", HttpStatus.BAD_REQUEST.value()),
    VIDEO_TOO_LARGE(80501, "Video size exceeds the maximum allowed limit (25MB)", HttpStatus.BAD_REQUEST.value()),

    COMMENT_NOT_FOUND(80600, "Comment not found", HttpStatus.NOT_FOUND.value()),
    ;

    private final int code;
    private final String message;
    private final int httpStatus;
}
