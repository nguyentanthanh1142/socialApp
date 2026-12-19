package com.ntt.identity_service.configuration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.common_lib.dto.ApiResponse;
import com.ntt.common_web.exception.CommonErrorCode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.util.ArrayList;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String[] PUBLIC_POST_ENDPOINTS = {
            "/auth/registration",
            "/auth/token",
            "/auth/introspect",
            "/auth/logout",
            "/auth/refresh",
            "/auth/outbound/authentication",
            "/auth/resend-verification"
    };

    private static final String[] DEV_SEED_POST_ENDPOINTS = {
            "/auth/seed-users",
            "/identity/auth/seed-users"
    };

    private static final String[] PUBLIC_GET_ENDPOINTS = {
            "/auth/verify",
            "/.well-known/jwks.json",
            "/identity/.well-known/jwks.json"
    };

    private static final String[] SWAGGER_ENDPOINTS = {
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html"
    };

    private static final String[] ACTUATOR_ENDPOINTS = {
            "/actuator/health",
            "/actuator/health/**",
            "/identity/actuator/health",
            "/identity/actuator/health/**"
    };

    private final CustomerJwtDecoder customerJwtDecoder;
    private final ObjectMapper objectMapper;
    private final boolean seedUsersEnabled;

    public SecurityConfig(
            CustomerJwtDecoder customerJwtDecoder,
            ObjectMapper objectMapper,
            @Value("${app.security.seed-users-enabled:false}") boolean seedUsersEnabled
    ) {
        this.customerJwtDecoder = customerJwtDecoder;
        this.objectMapper = objectMapper;
        this.seedUsersEnabled = seedUsersEnabled;
    }

    @Bean
    public JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint() {
        return new JwtAuthenticationEntryPoint(objectMapper);
    }

    @Bean
    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, accessDeniedException) -> {
            CommonErrorCode errorCode = CommonErrorCode.UNAUTHORIZED;
            response.setStatus(errorCode.getHttpStatus());
            response.setCharacterEncoding("UTF-8");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);

            ApiResponse<Void> body = ApiResponse.<Void>builder()
                    .code(errorCode.getCode())
                    .message(errorCode.getMessage())
                    .build();

            objectMapper.writeValue(response.getWriter(), body);
            response.flushBuffer();
        };
    }

    @Bean
    @Order(1)
    public SecurityFilterChain internalSecurityFilterChain(
            HttpSecurity http,
            @Qualifier("serviceJwtDecoder") JwtDecoder serviceJwtDecoder) throws Exception {
        return http
                .securityMatcher("/internal/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .anyRequest().hasAuthority("ROLE_SERVICE"))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt
                                .decoder(serviceJwtDecoder)
                                .jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()))
                .build();
    }

    @Bean
    @Order(2)
    @Profile({"local", "dev"})
    public SecurityFilterChain devSecurityFilterChain(HttpSecurity http) throws Exception {
        return configureHttpSecurity(http, true);
    }

    @Bean
    @Order(2)
    @Profile("!local & !dev")
    public SecurityFilterChain prodLikeSecurityFilterChain(HttpSecurity http) throws Exception {
        return configureHttpSecurity(http, seedUsersEnabled);
    }

    private SecurityFilterChain configureHttpSecurity(HttpSecurity httpSecurity, boolean allowSeed) throws Exception {
        List<String> postPermitAll = new ArrayList<>(List.of(PUBLIC_POST_ENDPOINTS));
        if (allowSeed) {
            postPermitAll.addAll(List.of(DEV_SEED_POST_ENDPOINTS));
        }

        httpSecurity
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(request -> {
                    request.requestMatchers(HttpMethod.POST, postPermitAll.toArray(String[]::new)).permitAll();
                    request.requestMatchers(HttpMethod.GET, PUBLIC_GET_ENDPOINTS).permitAll();
                    if (allowSeed) {
                        request.requestMatchers(SWAGGER_ENDPOINTS).permitAll();
                    }
                    request.requestMatchers(ACTUATOR_ENDPOINTS).permitAll();
                    request.anyRequest().authenticated();
                })
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwtConfigurer -> jwtConfigurer
                                .decoder(customerJwtDecoder)
                                .jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()));

        return httpSecurity.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter grantedAuthoritiesConverter = new JwtGrantedAuthoritiesConverter();
        grantedAuthoritiesConverter.setAuthorityPrefix("");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(grantedAuthoritiesConverter);
        return converter;
    }
}