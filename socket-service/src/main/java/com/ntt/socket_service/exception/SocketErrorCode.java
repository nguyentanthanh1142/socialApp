package com.ntt.socket_service.exception;

import com.ntt.common_lib.exception.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum SocketErrorCode implements BaseErrorCode {
    WEBSOCKET_CONNECTION_FAILED(11400, "WebSocket connection failed", HttpStatus.INTERNAL_SERVER_ERROR.value()),
    SESSION_NOT_FOUND(11401, "WebSocket session not found", HttpStatus.NOT_FOUND.value()),
    MESSAGE_DELIVERY_FAILED(11402, "Failed to deliver message over WebSocket", HttpStatus.INTERNAL_SERVER_ERROR.value()),
    ;

    private final int code;
    private final String message;
    private final int httpStatus;
}