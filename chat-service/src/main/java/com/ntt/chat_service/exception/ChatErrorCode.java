package com.ntt.chat_service.exception;

import com.ntt.common_lib.exception.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ChatErrorCode implements BaseErrorCode {
    CONVERSATION_NOT_FOUND(50400, "Chat conversation not found", HttpStatus.NOT_FOUND.value()),
    USER_NOT_EXISTED(50401, "User does not exist in conversation", HttpStatus.NOT_FOUND.value()),
    ;

    private final int code;
    private final String message;
    private final int httpStatus;
}