package com.ntt.common_web.exception;

import com.ntt.common_lib.exception.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum CommonErrorCode implements BaseErrorCode {
    UNCATEGORIZED_EXCEPTION(50000, "Uncategorized internal server error", HttpStatus.INTERNAL_SERVER_ERROR.value()),
    INVALID_KEY(50001, "Invalid validation message key", HttpStatus.BAD_REQUEST.value()),
    INVALID_REQUEST(50002, "Invalid request data", HttpStatus.BAD_REQUEST.value()),
    MALFORMED_JSON(50003, "Malformed JSON request body", HttpStatus.BAD_REQUEST.value()),
    METHOD_NOT_ALLOWED(50004, "HTTP method not supported", HttpStatus.METHOD_NOT_ALLOWED.value()),
    RESOURCE_NOT_FOUND(50005, "Requested resource not found", HttpStatus.NOT_FOUND.value()),

    UNAUTHENTICATED(50100, "Unauthenticated", HttpStatus.UNAUTHORIZED.value()),
    UNAUTHORIZED(50200, "You do not have permission to perform this action", HttpStatus.FORBIDDEN.value()),
    ;

    private final int code;
    private final String message;
    private final int httpStatus;
}
