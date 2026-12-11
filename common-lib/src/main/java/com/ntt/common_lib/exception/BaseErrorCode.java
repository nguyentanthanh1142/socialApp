package com.ntt.common_lib.exception;

public interface BaseErrorCode {
    int getCode();
    String getMessage();
    int getHttpStatus();
}
