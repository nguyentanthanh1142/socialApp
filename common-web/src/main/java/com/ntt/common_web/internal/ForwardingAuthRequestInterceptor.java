package com.ntt.common_web.internal;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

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
        template.removeHeader(HEADER_TRACE_ID);
        template.header(HEADER_TRACE_ID, traceId);

        String userId = resolveUserId(attrs);
        template.removeHeader(HEADER_USER_ID);
        if (StringUtils.hasText(userId)) {
            template.header(HEADER_USER_ID, userId);
        }

        template.removeHeader(HttpHeaders.AUTHORIZATION);
        if (attrs != null) {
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

    private String resolveUserId(ServletRequestAttributes attrs) {
        String userId = MDC.get("userId");
        if (StringUtils.hasText(userId)) {
            return userId.trim();
        }
        if (attrs != null) {
            String headerUserId = attrs.getRequest().getHeader(HEADER_USER_ID);
            if (StringUtils.hasText(headerUserId)) {
                return headerUserId.trim();
            }
        }
        return null;
    }

    private String resolveTraceId(ServletRequestAttributes attrs) {
        String traceId = MDC.get("traceId");
        if (StringUtils.hasText(traceId)) {
            return traceId.trim();
        }
        if (attrs != null) {
            String headerTraceId = attrs.getRequest().getHeader(HEADER_TRACE_ID);
            if (StringUtils.hasText(headerTraceId)) {
                return headerTraceId.trim();
            }
        }
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}