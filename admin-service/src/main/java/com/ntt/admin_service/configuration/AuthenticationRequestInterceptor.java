package com.ntt.admin_service.configuration;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Slf4j
public class AuthenticationRequestInterceptor implements RequestInterceptor {

    private static final String COOKIE_NAME = "ADMIN_TOKEN";
    private static final String TRACE_ID_HEADER = "X-Trace-Id";
    private static final String USER_ID_HEADER = "X-User-Id";

    @Override
    public void apply(RequestTemplate requestTemplate) {

        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            log.warn("[Feign Interceptor] Không tìm thấy RequestAttributes hiện tại (RequestContextHolder là null).");
            return;
        }

        HttpServletRequest request = attributes.getRequest();

        String authHeader = request.getHeader("Authorization");
        if (StringUtils.hasText(authHeader)) {
            requestTemplate.header("Authorization", authHeader);
        } else {
            String token = resolveTokenFromCookie(request);
            if (StringUtils.hasText(token)) {
                log.info("[Feign Interceptor] Lấy thành công token từ Cookie [{}]. Đang gán vào Bearer Token...", COOKIE_NAME);
                requestTemplate.header("Authorization", "Bearer " + token);
            } else {
                log.warn("[Feign Interceptor] Cảnh báo: Không tìm thấy Authorization Header lẫn Cookie [{}] trong request gốc!", COOKIE_NAME);
            }
        }

        String traceId = resolveTraceId(request);
        if (StringUtils.hasText(traceId)) {
            requestTemplate.header(TRACE_ID_HEADER, traceId);
        }

        String userId = resolveUserId(request);
        if (StringUtils.hasText(userId)) {
            requestTemplate.header(USER_ID_HEADER, userId);
        }
    }

    private String resolveTraceId(HttpServletRequest request) {
        String headerTraceId = request.getHeader(TRACE_ID_HEADER);
        if (StringUtils.hasText(headerTraceId)) {
            return headerTraceId;
        }
        String mdcTraceId = MDC.get("traceId");
        if (StringUtils.hasText(mdcTraceId)) {
            return mdcTraceId;
        }
        return MDC.get("X-Trace-Id");
    }

    private String resolveUserId(HttpServletRequest request) {
        String headerUserId = request.getHeader(USER_ID_HEADER);
        if (StringUtils.hasText(headerUserId)) {
            return headerUserId;
        }

        String mdcUserId = MDC.get("userId");
        if (StringUtils.hasText(mdcUserId)) {
            return mdcUserId;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()) {
            Object principal = authentication.getPrincipal();
            if (principal instanceof Jwt jwt && StringUtils.hasText(jwt.getSubject())) {
                return jwt.getSubject();
            }
            String name = authentication.getName();
            if (StringUtils.hasText(name) && !"anonymousUser".equalsIgnoreCase(name)) {
                return name;
            }
        }
        return null;
    }

    private String resolveTokenFromCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            log.debug("[Jwt Cookie] Request không chứa bất kỳ cookie nào.");
            return null;
        }

        log.debug("[Jwt Cookie] Đang quét tổng số {} cookie có trong request...", cookies.length);
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                log.debug("[Jwt Cookie] Đã tìm thấy cookie khớp tên: {}", COOKIE_NAME);
                return cookie.getValue();
            }
        }

        log.debug("[Jwt Cookie] Không tìm thấy cookie có tên [{}]", COOKIE_NAME);
        return null;
    }
}