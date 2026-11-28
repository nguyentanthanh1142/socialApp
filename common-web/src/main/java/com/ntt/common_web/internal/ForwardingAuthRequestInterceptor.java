package com.ntt.common_web.internal;

import java.util.UUID;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public class ForwardingAuthRequestInterceptor implements RequestInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ForwardingAuthRequestInterceptor.class);

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_TRACE_ID = "X-Trace-Id";

    private final ServiceTokenGenerator tokens;

    public ForwardingAuthRequestInterceptor(ServiceTokenGenerator tokens) {
        this.tokens = tokens;
    }

    @Override
    public void apply(RequestTemplate template) {
        ServletRequestAttributes attrs = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra
                ? sra
                : null;

        String traceId = resolveTraceId(attrs);
        template.header(HEADER_TRACE_ID, traceId);

        if (attrs != null) {
            String userId = attrs.getRequest().getHeader(HEADER_USER_ID);
            if (StringUtils.hasText(userId)) {
                template.header(HEADER_USER_ID, userId);
            }

            String authHeader = attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
            if (StringUtils.hasText(authHeader)) {
                template.header(HttpHeaders.AUTHORIZATION, authHeader);
                log.debug("Internal Feign {} {} [traceId={}] -> auth source: forwarded-user-token",
                        template.method(), template.url(), traceId);
                return;
            }
        }

        template.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.generate());
        log.debug("Internal Feign {} {} [traceId={}] -> auth source: service-token",
                template.method(), template.url(), traceId);
    }

    private String resolveTraceId(ServletRequestAttributes attrs) {
        String traceId = MDC.get("traceId");
        if (StringUtils.hasText(traceId)) {
            return traceId;
        }
        if (attrs != null) {
            String headerTraceId = attrs.getRequest().getHeader(HEADER_TRACE_ID);
            if (StringUtils.hasText(headerTraceId)) {
                return headerTraceId;
            }
        }
        return UUID.randomUUID().toString();
    }
}