package com.ntt.identity_service.exception;

import com.ntt.common_lib.exception.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum IdentityErrorCode implements BaseErrorCode {
    // 101xx: Authentication & Token Errors (401 Unauthorized)
    TOKEN_EXPIRED(10101, "Your token has expired", HttpStatus.UNAUTHORIZED.value()),
    TOKEN_INVALID(10102, "Your token is invalid", HttpStatus.UNAUTHORIZED.value()),

    // 102xx: Authorization & Permission Errors (403 Forbidden / 400 Bad Request)
    EMAIL_NOT_VERIFIED(10201, "Email address has not been verified yet", HttpStatus.FORBIDDEN.value()),
    USER_BANNED(10202, "User account is banned", HttpStatus.FORBIDDEN.value()),
    EMAIL_ALREADY_VERIFIED(10203, "Email is already verified", HttpStatus.BAD_REQUEST.value()),

    // 103xx: User Data Validation Errors (400 Bad Request / 404 Not Found)
    USER_NOT_EXISTED(10300, "User does not exist", HttpStatus.NOT_FOUND.value()),
    USER_EXISTED(10301, "User already exists", HttpStatus.BAD_REQUEST.value()),
    USERNAME_INVALID(10302, "Username must be at least {min} characters", HttpStatus.BAD_REQUEST.value()),
    PASSWORD_INVALID(10303, "Password must be at least {min} characters", HttpStatus.BAD_REQUEST.value()),
    INVALID_DOB(10304, "Your age must be at least {min}", HttpStatus.BAD_REQUEST.value()),
    USER_STATUS_UNCHANGED(10305, "User status is already updated to this state", HttpStatus.BAD_REQUEST.value()),

    // 104xx: Rate Limit Errors (429 Too Many Requests)
    TOO_MANY_REQUESTS(10400, "Too many requests, please try again later", HttpStatus.TOO_MANY_REQUESTS.value()),
    ;

    private final int code;
    private final String message;
    private final int httpStatus;
}