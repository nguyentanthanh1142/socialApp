package com.ntt.file_service.exception;

import com.ntt.common_lib.exception.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum FileErrorCode implements BaseErrorCode {
    FILE_NOT_FOUND(70400, "Cannot get file or file not found", HttpStatus.NOT_FOUND.value()),
    FILE_UPLOAD_FAILED(70401, "Failed to upload file to cloud storage", HttpStatus.INTERNAL_SERVER_ERROR.value()),
    INVALID_FILE_FORMAT(70402, "Invalid file format or extension", HttpStatus.BAD_REQUEST.value()),
    FILE_SIZE_EXCEEDED(70403, "File size exceeds the allowable limit", HttpStatus.BAD_REQUEST.value()),
    ;

    private final int code;
    private final String message;
    private final int httpStatus;
}