package com.ntt.api_gateway.configuration;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.common_lib.dto.ApiResponse;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PACKAGE, makeFinal = true)
public class AuthenticationFilter implements GlobalFilter, Ordered {

    private static final String HEADER_USER_ID = "X-User-Id";
    private static final String HEADER_TRACE_ID = "X-Trace-Id";
    private static final String ADMIN_COOKIE_NAME = "ADMIN_TOKEN";

    ReactiveJwtDecoder jwtDecoder;
    ObjectMapper mapper;

    @NonFinal
    String[] publicEndpoints = {
            "/identity/auth/.*",
            "/identity/users/registration",
            "/identity/\\.well-known/jwks\\.json",
            "/\\.well-known/jwks\\.json",
            "/file/media/download/.*",
            "/admin/login",
            "/admin/css/.*",
            "/admin/webjars/.*",
            "/admin/auth/.*",
            "/.*/v3/api-docs.*",
            "/.*/swagger-ui/.*",
            "/.*/swagger-ui.html",
            "/socket.io/.*"
    };

    @Value("${app.api-prefix}")
    @NonFinal
    String appApiPrefix;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String traceId = resolveOrGenerateTraceId(request);

        ServerHttpRequest sanitizedRequest = request.mutate()
                .headers(headers -> {
                    headers.remove(HEADER_USER_ID);
                    headers.set(HEADER_TRACE_ID, traceId);
                })
                .build();

        exchange.getResponse().getHeaders().set(HEADER_TRACE_ID, traceId);
        ServerWebExchange workingExchange = exchange.mutate().request(sanitizedRequest).build();

        if (isPublicEndpoint(sanitizedRequest)) {
            return chain.filter(workingExchange);
        }

        String token = extractToken(sanitizedRequest);
        if (token == null || token.isBlank()) {
            return unauthenticated(workingExchange.getResponse());
        }

        return jwtDecoder.decode(token)
                .flatMap(jwt -> {
                    String userId = jwt.getSubject();
                    if (userId == null || userId.isBlank()) {
                        log.warn("JWT missing subject claim [traceId={}]", traceId);
                        return unauthenticated(workingExchange.getResponse());
                    }

                    ServerHttpRequest authenticatedRequest = sanitizedRequest.mutate()
                            .header(HEADER_USER_ID, userId)
                            .build();

                    return chain.filter(workingExchange.mutate().request(authenticatedRequest).build());
                })
                .onErrorResume(JwtException.class, e -> {
                    log.warn("JWT verification failed [traceId={}]: {}", traceId, e.getMessage());
                    return unauthenticated(workingExchange.getResponse());
                })
                .onErrorResume(Exception.class, e -> {
                    log.error("Unexpected authentication error [traceId={}]: {}", traceId, e.getMessage());
                    return unauthenticated(workingExchange.getResponse());
                });
    }

    @Override
    public int getOrder() {
        return -1;
    }

    private boolean isPublicEndpoint(ServerHttpRequest request) {
        String path = request.getURI().getPath();
        return Arrays.stream(publicEndpoints)
                .anyMatch(endpoint -> path.matches(appApiPrefix + endpoint));
    }

    private Mono<Void> unauthenticated(ServerHttpResponse response) {
        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(1401)
                .message("Unauthenticated")
                .build();

        byte[] bytes;
        try {
            bytes = mapper.writeValueAsString(apiResponse).getBytes(StandardCharsets.UTF_8);
        } catch (JsonProcessingException e) {
            bytes = "{\"code\":1401,\"message\":\"Unauthenticated\"}".getBytes(StandardCharsets.UTF_8);
        }

        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        return response.writeWith(Mono.just(response.bufferFactory().wrap(bytes)));
    }

    private String extractToken(ServerHttpRequest request) {
        List<String> authHeader = request.getHeaders().get(HttpHeaders.AUTHORIZATION);
        if (!CollectionUtils.isEmpty(authHeader)) {
            String bearerToken = authHeader.getFirst();
            if (bearerToken != null && bearerToken.regionMatches(true, 0, "Bearer ", 0, 7)) {
                return bearerToken.substring(7).trim();
            }
        }

        String path = request.getURI().getPath();
        if (path.startsWith(appApiPrefix + "/admin")) {
            var cookie = request.getCookies().getFirst(ADMIN_COOKIE_NAME);
            if (cookie != null) {
                return cookie.getValue();
            }
        }

        return null;
    }

    private String resolveOrGenerateTraceId(ServerHttpRequest request) {
        String traceId = request.getHeaders().getFirst(HEADER_TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        }
        return traceId;
    }
}