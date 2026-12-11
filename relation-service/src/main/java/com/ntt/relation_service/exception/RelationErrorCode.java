package com.ntt.relation_service.exception;

import com.ntt.common_lib.exception.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum RelationErrorCode implements BaseErrorCode {
    RELATIONSHIP_NOT_FOUND(90400, "Relationship not found", HttpStatus.NOT_FOUND.value()),
    ALREADY_FOLLOWED(90401, "You are already following this user", HttpStatus.BAD_REQUEST.value()),
    CANNOT_FOLLOW_SELF(90402, "You cannot perform relationship actions on yourself", HttpStatus.BAD_REQUEST.value()),
    USER_BLOCKED(90403, "Cannot perform action because user is blocked", HttpStatus.BAD_REQUEST.value()),
    ALREADY_FRIENDS(90404, "You are already friends with this user", HttpStatus.BAD_REQUEST.value()),
    ACTION_NOT_ALLOWED(90405, "Action not allowed due to current relationship status", HttpStatus.BAD_REQUEST.value()),
    ;

    private final int code;
    private final String message;
    private final int httpStatus;
}