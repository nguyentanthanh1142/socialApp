package com.ntt.api_gateway.configuration;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.api_gateway.service.IdentityService;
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
    IdentityService identityService;
    ObjectMapper mapper;

    @NonFinal
    String[] publicEndpoints = {
            "/identity/auth/.*",
            "/identity/users/registration",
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


        if(isPublicEndpoint(sanitizedRequest))
        {
            return chain.filter(workingExchange);
        }

        String token = extractToken(sanitizedRequest);
        if (token == null || token.isBlank()) {
            return unauthenticated(workingExchange.getResponse());
        }

        return identityService.introspect(token)
                .map(res -> res != null ? res.getResult() : null)
                .onErrorResume(e -> {
                    log.warn("introspect failed: {}", e.getMessage());
                    return Mono.just(null);
                })
                .flatMap(result -> {
                    if (result == null || !result.isValid()) {
                        return unauthenticated(exchange.getResponse());
                    }


                    ServerHttpRequest.Builder requestBuilder = sanitizedRequest.mutate();
                    if (result.getUserId() != null && !result.getUserId().isBlank()) {
                        requestBuilder.header(HEADER_USER_ID, result.getUserId());
                    }

                    ServerWebExchange mutatedExchange = exchange.mutate()
                            .request(requestBuilder.build())
                            .build();

                    return chain.filter(mutatedExchange);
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

    Mono<Void> unauthenticated(ServerHttpResponse response) {
        String body;
        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(1401)
                .message("Unauthenticated")
                .build();
        try {
            body = mapper.writeValueAsString(apiResponse);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);

        return response.writeWith(
                Mono.just(response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8))));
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
            var cookie = request.getCookies().getFirst("ADMIN_TOKEN");
            if (cookie != null) {
                return cookie.getValue();
            }
        }

        return null;
    }

    private String resolveOrGenerateTraceId(ServerHttpRequest request){
        String traceId = request.getHeaders().getFirst(HEADER_TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        }
        return traceId;
    }
}