package com.ntt.admin_service.controller;

import com.ntt.admin_service.dto.request.AdminLoginRequest;
import com.ntt.admin_service.dto.response.AuthenticationResponse;
import com.ntt.admin_service.service.AdminAuthService;

import com.ntt.common_lib.dto.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import lombok.experimental.NonFinal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.Map;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AdminAuthController {

    AdminAuthService adminAuthService;

    @Value("${app.jwt.cookie-name:ADMIN_TOKEN}")
    @NonFinal
    String cookieName;

    @Value("${app.jwt.cookie-secure:false}")
    @NonFinal
    boolean cookieSecure;

    @Value("${app.jwt.cookie-max-age-seconds:604800}")
    @NonFinal
    long cookieMaxAgeSeconds;

    @PostMapping("/login")
    public ApiResponse<Void> login(
            @RequestBody AdminLoginRequest request,
            HttpServletResponse response) {
        AuthenticationResponse auth = adminAuthService.login(request.getUsername(), request.getPassword());

        ResponseCookie cookie = ResponseCookie.from(cookieName, auth.getToken())
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/")
                .maxAge(cookieMaxAgeSeconds)
                .sameSite("Lax")
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());

        return ApiResponse.<Void>builder()
                .message("Admin login successful")
                .build();
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @CookieValue(name = "${app.jwt.cookie-name:ADMIN_TOKEN}", required = false) String token,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader,
            HttpServletResponse response) {
        String rawToken = extractToken(token, authHeader);
        adminAuthService.logout(rawToken);

        ResponseCookie expiredCookie = ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/")
                .maxAge(0)
                .sameSite("Lax")
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, expiredCookie.toString());

        return ApiResponse.<Void>builder()
                .message("Logged out successfully")
                .build();
    }

    @GetMapping("/check-auth")
    public ApiResponse<Map<String,Boolean>> checkAuth(
            @CookieValue(name = "${app.jwt.cookie-name:ADMIN_TOKEN}", required = false) String token) {
        boolean isAuthenticated = token != null && !token.isBlank()
                && adminAuthService.validateToken(token.trim());

        return ApiResponse.<Map<String,Boolean>>builder()
                .result(Collections.singletonMap("authenticated", isAuthenticated))
                .message("Auth check status")
                .build();
    }

    private String extractToken(String cookieToken, String authHeader) {
        if (cookieToken != null && !cookieToken.isBlank()) {
            return cookieToken.trim();
        }
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String bearer = authHeader.substring(7).trim();
            return bearer.isEmpty() ? null : bearer;
        }
        return null;
    }
}