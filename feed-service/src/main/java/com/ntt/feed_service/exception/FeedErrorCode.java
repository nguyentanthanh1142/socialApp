package com.ntt.feed_service.exception;

import com.ntt.common_lib.exception.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum FeedErrorCode implements BaseErrorCode {
    POST_NOT_FOUND(60400, "Post not found", HttpStatus.NOT_FOUND.value()),
    COMMENT_NOT_FOUND(60401, "Comment not found", HttpStatus.NOT_FOUND.value()),
    USER_NOT_EXISTED(60402, "User does not exist", HttpStatus.NOT_FOUND.value()),
    ;

    private final int code;
    private final String message;
    private final int httpStatus;
}