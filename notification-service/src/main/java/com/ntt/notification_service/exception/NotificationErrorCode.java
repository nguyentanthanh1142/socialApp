package com.ntt.notification_service.exception;

import com.ntt.common_lib.exception.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum NotificationErrorCode implements BaseErrorCode {
    CANNOT_SEND_EMAIL(30400, "Cannot send email", HttpStatus.INTERNAL_SERVER_ERROR.value()),
    NOTIFICATION_NOT_FOUND(30401, "Notification not found", HttpStatus.NOT_FOUND.value()),
    TEMPLATE_NOT_FOUND(30402, "Notification template not found", HttpStatus.NOT_FOUND.value()),
    RECIPIENT_INVALID(30403, "Invalid email address or recipient", HttpStatus.BAD_REQUEST.value()),
    ;

    private final int code;
    private final String message;
    private final int httpStatus;
}