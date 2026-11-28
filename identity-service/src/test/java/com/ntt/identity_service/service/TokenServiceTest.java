package com.ntt.identity_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TokenServiceTest {

    @Mock
    StringRedisTemplate redisTemplate;

    @Mock
    ValueOperations<String, String> valueOperations;

    @InjectMocks
    TokenService tokenService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void generateVerificationToken_success() {
        String userId = "user123";
        when(valueOperations.get(anyString())).thenReturn(null);

        String token = tokenService.generateVerificationToken(userId);

        assertNotNull(token);
        verify(valueOperations, times(2)).set(anyString(), anyString(), eq(15L), eq(TimeUnit.MINUTES));
    }

    @Test
    void verifyToken_success() {
        String token = "test-token-uuid";
        String userId = "user123";
        when(valueOperations.get("verify:token:" + token)).thenReturn(userId);

        String result = tokenService.verifyToken(token);

        assertEquals(userId, result);
    }

    @Test
    void invalidToken_success() {
        String token = "test-token-uuid";
        String userId = "user123";
        when(valueOperations.get("verify:token:" + token)).thenReturn(userId);

        tokenService.invalidToken(token);

        verify(redisTemplate).delete("verify:token:" + token);
        verify(redisTemplate).delete("verify:user:" + userId);
    }

    @Test
    void hasResendCooldown_true() {
        String email = "test@example.com";
        when(redisTemplate.hasKey("resend_cooldown:" + email)).thenReturn(true);

        boolean result = tokenService.hasResendCooldown(email);

        assertTrue(result);
    }

    @Test
    void setResendCooldown_success() {
        String email = "test@example.com";

        tokenService.setResendCooldown(email);

        verify(valueOperations).set(eq("resend_cooldown:" + email), eq("ACTIVE"), eq(60L), eq(TimeUnit.SECONDS));
    }
}