package com.ntt.common_web.outbound;

import com.ntt.common_web.ServiceCallException;
import feign.Response;
import feign.codec.ErrorDecoder;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;

public class OutboundErrorDecoder implements ErrorDecoder {

    private static final Logger log = LoggerFactory.getLogger(OutboundErrorDecoder.class);
    private final ErrorDecoder defaultDecoder = new Default();

    @Override
    public Exception decode(String methodKey, Response response) {
        String traceId = currentTraceId();
        int status = response.status();

        log.warn("Outbound HTTP call failed [method={}, status={}, traceId={}]",
                methodKey, status, traceId);

        if (status == 400 || status == 401 || status == 403) {
            return new ServiceCallException(
                    HttpStatus.BAD_GATEWAY.value(),
                    "EXTERNAL_AUTH_OR_REQUEST_FAILED: External provider rejected request (status=" + status + ")"
            );
        }

        if (status == 429) {
            return new ServiceCallException(
                    HttpStatus.TOO_MANY_REQUESTS.value(),
                    "EXTERNAL_RATE_LIMITED: External provider rate limit exceeded"
            );
        }

        if (status >= 500) {
            return new ServiceCallException(
                    HttpStatus.SERVICE_UNAVAILABLE.value(),
                    "EXTERNAL_SERVICE_UNAVAILABLE: External provider unavailable (status=" + status + ")"
            );
        }

        Exception decoded = defaultDecoder.decode(methodKey, response);
        return new ServiceCallException(
                HttpStatus.BAD_GATEWAY.value(),
                "EXTERNAL_CALL_ERROR: " + decoded.getMessage()
        );
    }

    private String currentTraceId() {
        String traceId = MDC.get("traceId");
        if (traceId == null || traceId.isBlank()) {
            return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        }
        return traceId.trim();
    }
}