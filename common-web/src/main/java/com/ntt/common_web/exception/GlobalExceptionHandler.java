package com.ntt.common_web.exception;


import com.ntt.common_lib.dto.ApiResponse;
import com.ntt.common_lib.exception.AppException;
import com.ntt.common_lib.exception.BaseErrorCode;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String TRACE_ID_KEY = "traceId";

    @ExceptionHandler(AppException.class)
    public ResponseEntity<ApiResponse<Void>> handleAppException(AppException ex) {
        BaseErrorCode errorCode = ex.getErrorCode();
        log.warn("[traceId={}] Business exception: code={}, message={}",
                MDC.get(TRACE_ID_KEY), errorCode.getCode(), ex.getMessage());

        return buildResponse(errorCode, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidationException(MethodArgumentNotValidException ex) {
        ObjectError firstError = ex.getBindingResult().getAllErrors().isEmpty()
                ? null
                : ex.getBindingResult().getAllErrors().getFirst();

        String messageKey = (firstError != null) ? firstError.getDefaultMessage() : null;
        BaseErrorCode errorCode = CommonErrorCode.INVALID_KEY;
        Map<String, Object> attributes = null;

        if (messageKey != null) {
            try {
                errorCode = CommonErrorCode.valueOf(messageKey);
            } catch (IllegalArgumentException ignored) {
                // Nếu messageKey không trùng enum thì dùng message gốc từ annotation validation
            }
        }

        if (firstError != null) {
            try {
                ConstraintViolation<?> violation = firstError.unwrap(ConstraintViolation.class);
                attributes = violation.getConstraintDescriptor().getAttributes();
            } catch (Exception ignored) {
                // Bỏ qua nếu error không unwrap được sang ConstraintViolation
            }
        }

        String resolvedMessage;
        if (errorCode != CommonErrorCode.INVALID_KEY) {
            resolvedMessage = (attributes != null)
                    ? mapAttributes(errorCode.getMessage(), attributes)
                    : errorCode.getMessage();
        } else if (firstError instanceof FieldError fieldError && fieldError.getDefaultMessage() != null) {
            resolvedMessage = fieldError.getField() + ": " + fieldError.getDefaultMessage();
        } else {
            resolvedMessage = CommonErrorCode.INVALID_REQUEST.getMessage();
        }

        log.warn("[traceId={}] Validation failed: {}", MDC.get(TRACE_ID_KEY), resolvedMessage);
        return buildResponse(errorCode, resolvedMessage);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex) {
        String message = ex.getConstraintViolations().stream()
                .findFirst()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .orElse(CommonErrorCode.INVALID_REQUEST.getMessage());

        log.warn("[traceId={}] Constraint violation: {}", MDC.get(TRACE_ID_KEY), message);
        return buildResponse(CommonErrorCode.INVALID_REQUEST, message);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        log.warn("[traceId={}] Access denied: {}", MDC.get(TRACE_ID_KEY), ex.getMessage());
        return buildResponse(CommonErrorCode.UNAUTHORIZED, CommonErrorCode.UNAUTHORIZED.getMessage());
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleBadRequestExceptions(Exception ex) {
        log.warn("[traceId={}] Bad request: {}", MDC.get(TRACE_ID_KEY), ex.getMessage());
        return buildResponse(CommonErrorCode.INVALID_REQUEST, CommonErrorCode.INVALID_REQUEST.getMessage());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return buildResponse(CommonErrorCode.METHOD_NOT_ALLOWED, ex.getMessage());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResourceFound(NoResourceFoundException ex) {
        return buildResponse(CommonErrorCode.RESOURCE_NOT_FOUND, CommonErrorCode.RESOURCE_NOT_FOUND.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUncategorizedException(Exception ex) {
        log.error("[traceId={}] Unhandled system exception", MDC.get(TRACE_ID_KEY), ex);
        return buildResponse(
                CommonErrorCode.UNCATEGORIZED_EXCEPTION,
                CommonErrorCode.UNCATEGORIZED_EXCEPTION.getMessage()
        );
    }

    private ResponseEntity<ApiResponse<Void>> buildResponse(BaseErrorCode errorCode, String message) {
        ApiResponse<Void> body = ApiResponse.<Void>builder()
                .code(errorCode.getCode())
                .message(message)
                .build();
        return ResponseEntity.status(errorCode.getHttpStatus()).body(body);
    }

    private String mapAttributes(String message, Map<String, Object> attributes) {
        String result = message;
        for (Map.Entry<String, Object> entry : attributes.entrySet()) {
            if (entry.getValue() != null) {
                result = result.replace("{" + entry.getKey() + "}", entry.getValue().toString());
            }
        }
        return result;
    }
}