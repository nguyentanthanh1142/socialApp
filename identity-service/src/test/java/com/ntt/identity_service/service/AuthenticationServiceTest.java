package com.ntt.identity_service.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;

import java.util.Optional;
import java.util.Set;

import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import com.ntt.identity_service.dto.request.*;
import com.ntt.identity_service.dto.response.*;
import com.ntt.identity_service.entity.Role;
import com.ntt.identity_service.entity.User;
import com.ntt.identity_service.enums.UserStatus;
import com.ntt.identity_service.exception.AppException;
import com.ntt.identity_service.exception.ErrorCode;
import com.ntt.identity_service.mapper.UserMapper;
import com.ntt.identity_service.repository.InvalidatedTokenRepository;
import com.ntt.identity_service.repository.UserRepository;
import com.ntt.identity_service.repository.httpClient.OutboundIdentityClient;
import com.ntt.identity_service.repository.httpClient.OutboundUserClient;
import com.ntt.identity_service.repository.httpClient.ProfileClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

@SpringBootTest
@TestPropertySource("/test.properties")
class AuthenticationServiceTest {

    @Autowired
    AuthenticationService authenticationService;

    @MockBean
    UserRepository userRepository;

    @MockBean
    InvalidatedTokenRepository invalidatedTokenRepository;

    @MockBean
    OutboundIdentityClient outboundIdentityClient;

    @MockBean
    OutboundUserClient outboundUserClient;

    @MockBean
    ProfileClient profileClient;

    @MockBean
    TokenService tokenService;

    @MockBean
    UserService userService;

    @MockBean
    UserMapper userMapper;

    @MockBean
    KafkaTemplate<String, Object> kafkaTemplate;

    private User user;
    private AuthenticationRequest request;
    private String validTokenStr;

    @BeforeEach
    void setUp() throws Exception {
        ReflectionTestUtils.setField(authenticationService, "signerKey", "1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef");
        ReflectionTestUtils.setField(authenticationService, "validDuration", 3600L);
        ReflectionTestUtils.setField(authenticationService, "refreshDuration", 36000L);
        ReflectionTestUtils.setField(authenticationService, "outboundClientId", "client-id");
        ReflectionTestUtils.setField(authenticationService, "outboundClientSecret", "client-secret");
        ReflectionTestUtils.setField(authenticationService, "redirectUrl", "http://localhost");

        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(10);
        String encodedPass = passwordEncoder.encode("password123");

        user = User.builder()
                .id("user-id-123")
                .username("john_doe")
                .email("john@example.com")
                .password(encodedPass)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .isFirstLogin(false)
                .roles(Set.of(Role.builder().name("USER").build()))
                .build();

        request = AuthenticationRequest.builder()
                .username("john_doe")
                .password("password123")
                .build();

        JWSHeader header = new JWSHeader(com.nimbusds.jose.JWSAlgorithm.HS512);
        java.time.Instant now = java.time.Instant.now();
        com.nimbusds.jwt.JWTClaimsSet claimsSet = new com.nimbusds.jwt.JWTClaimsSet.Builder()
                .subject("john_doe")
                .issuer("ntt.com")
                .issueTime(java.util.Date.from(now))
                .expirationTime(java.util.Date.from(now.plusSeconds(3600)))
                .jwtID(java.util.UUID.randomUUID().toString())
                .build();

        Payload payload = new com.nimbusds.jose.Payload(claimsSet.toJSONObject());
        com.nimbusds.jose.JWSObject jwsObject = new com.nimbusds.jose.JWSObject(header, payload);
        jwsObject.sign(new MACSigner("1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef".getBytes()));
        validTokenStr = jwsObject.serialize();
    }

    @Test
    void authenticated_success() {
        Mockito.when(userRepository.findByUsernameOrEmail(anyString())).thenReturn(Optional.of(user));

        AuthenticationResponse response = authenticationService.authenticated(request);

        assertNotNull(response);
        assertTrue(response.isAuthenticated());
        assertNotNull(response.getToken());
    }

    @Test
    void authenticated_userNotFound_fail() {
        Mockito.when(userRepository.findByUsernameOrEmail(anyString())).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class, () -> authenticationService.authenticated(request));
        assertEquals(ErrorCode.USER_NOT_EXISTED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    void authenticated_wrongPassword_fail() {
        AuthenticationRequest wrongReq = AuthenticationRequest.builder()
                .username("john_doe")
                .password("wrongpassword")
                .build();

        Mockito.when(userRepository.findByUsernameOrEmail(anyString())).thenReturn(Optional.of(user));

        AppException exception = assertThrows(AppException.class, () -> authenticationService.authenticated(wrongReq));
        assertEquals(ErrorCode.UNAUTHENTICATED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    void authenticated_userBanned_fail() {
        user.setStatus(UserStatus.BANNED);
        Mockito.when(userRepository.findByUsernameOrEmail(anyString())).thenReturn(Optional.of(user));

        AppException exception = assertThrows(AppException.class, () -> authenticationService.authenticated(request));
        assertEquals(ErrorCode.USER_BANNED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    void authenticated_emailNotVerified_fail() {
        user.setEmailVerified(false);
        Mockito.when(userRepository.findByUsernameOrEmail(anyString())).thenReturn(Optional.of(user));

        AppException exception = assertThrows(AppException.class, () -> authenticationService.authenticated(request));
        assertEquals(ErrorCode.EMAIL_NOT_VERIFIED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    void introspect_invalidToken_returnsFalse() throws Exception {
        com.nimbusds.jose.JWSHeader header = new com.nimbusds.jose.JWSHeader(com.nimbusds.jose.JWSAlgorithm.HS512);
        java.time.Instant now = java.time.Instant.now();
        com.nimbusds.jwt.JWTClaimsSet claimsSet = new com.nimbusds.jwt.JWTClaimsSet.Builder()
                .subject("user-id-123")
                .issuer("ntt.com")
                .issueTime(java.util.Date.from(now.minusSeconds(3600)))
                .expirationTime(java.util.Date.from(now.minusSeconds(1800)))
                .jwtID(java.util.UUID.randomUUID().toString())
                .build();

        Payload payload = new Payload(claimsSet.toJSONObject());
        com.nimbusds.jose.JWSObject jwsObject = new com.nimbusds.jose.JWSObject(header, payload);
        jwsObject.sign(new MACSigner("1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef".getBytes()));
        String tokenStr = jwsObject.serialize();

        IntrospectRequest introspectRequest = IntrospectRequest.builder()
                .token(tokenStr)
                .build();

        IntrospectResponse response = authenticationService.introspect(introspectRequest);

        assertNotNull(response);
        assertFalse(response.isValid());
    }

    @Test
    void logout_success() throws Exception {
        LogoutRequest logoutRequest = LogoutRequest.builder()
                .token(validTokenStr)
                .build();

        Mockito.when(invalidatedTokenRepository.existsById(anyString())).thenReturn(false);
        assertDoesNotThrow(() -> authenticationService.logout(logoutRequest));
    }

    @Test
    void checkAuth_userExists_success() {
        Mockito.when(userRepository.findById("user-id-123")).thenReturn(Optional.of(user));

        AuthCheckResponse response = authenticationService.checkAuth("user-id-123");

        assertNotNull(response);
        assertTrue(response.isAuthenticated());
    }

    @Test
    void checkAuth_userNotFound_returnsUnauthenticated() {
        Mockito.when(userRepository.findById("unknown")).thenReturn(Optional.empty());

        AuthCheckResponse response = authenticationService.checkAuth("unknown");

        assertNotNull(response);
        assertFalse(response.isAuthenticated());
    }

    @Test
    void verifyEmail_success() {
        Mockito.when(tokenService.verifyToken("valid-token")).thenReturn("user-id-123");
        user.setEmailVerified(false);
        Mockito.when(userRepository.findById("user-id-123")).thenReturn(Optional.of(user));
        Mockito.when(userRepository.save(any(User.class))).thenReturn(user);

        VerifyEmailResponse response = authenticationService.verifyEmail("valid-token");

        assertNotNull(response);
        assertTrue(response.isVerified());
    }

    @Test
    void verifyEmail_tokenInvalid_throwsException() {
        Mockito.when(tokenService.verifyToken("invalid-token")).thenReturn(null);

        AppException exception = assertThrows(AppException.class, () -> authenticationService.verifyEmail("invalid-token"));
        assertEquals(ErrorCode.TOKEN_INVALID.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    void refreshToken_success() throws Exception {
        RefreshRequest refreshRequest = RefreshRequest.builder()
                .token(validTokenStr)
                .build();

        Mockito.when(invalidatedTokenRepository.existsById(anyString())).thenReturn(false);
        Mockito.when(userRepository.findByUsername("john_doe")).thenReturn(Optional.of(user));

        AuthenticationResponse response = authenticationService.refreshToken(refreshRequest);

        assertNotNull(response);
        assertTrue(response.isAuthenticated());
        assertNotNull(response.getToken());
    }

    @Test
    void outboundAuthentication_existingUser_success() {
        ExchangeTokenResponse exchangeResponse = ExchangeTokenResponse.builder()
                .accessToken("mock-access-token")
                .build();
        OutboundUserResponse outboundUserResponse = OutboundUserResponse.builder()
                .email("john@example.com")
                .givenName("John")
                .familyName("Doe")
                .picture("pic.jpg")
                .build();

        Mockito.when(outboundIdentityClient.exchangeToken(any(ExchangeTokenRequest.class))).thenReturn(exchangeResponse);
        Mockito.when(outboundUserClient.exchangeToken(anyString(), anyString())).thenReturn(outboundUserResponse);
        Mockito.when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(user));
        Mockito.when(userRepository.save(any(User.class))).thenReturn(user);

        AuthenticationResponse response = authenticationService.outboundAuthentication("auth-code");

        assertNotNull(response);
        assertTrue(response.isAuthenticated());
    }

    @Test
    void outboundAuthentication_newUser_success() {
        ExchangeTokenResponse exchangeResponse = ExchangeTokenResponse.builder()
                .accessToken("mock-access-token")
                .build();
        OutboundUserResponse outboundUserResponse = OutboundUserResponse.builder()
                .email("newuser@example.com")
                .givenName("New")
                .familyName("User")
                .picture("pic.jpg")
                .build();

        Mockito.when(outboundIdentityClient.exchangeToken(any(ExchangeTokenRequest.class))).thenReturn(exchangeResponse);
        Mockito.when(outboundUserClient.exchangeToken(anyString(), anyString())).thenReturn(outboundUserResponse);
        Mockito.when(userRepository.findByEmail("newuser@example.com")).thenReturn(Optional.empty());
        Mockito.when(userRepository.saveAndFlush(any(User.class))).thenReturn(user);

        AuthenticationResponse response = authenticationService.outboundAuthentication("auth-code");

        assertNotNull(response);
        assertTrue(response.isAuthenticated());
    }

    @Test
    void resendVerificationEmail_success() {
        ResendVerificationRequest req = ResendVerificationRequest.builder()
                .email("john@example.com")
                .build();

        Mockito.when(tokenService.hasResendCooldown(anyString())).thenReturn(false);
        Mockito.when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(user));
        user.setEmailVerified(false);
        Mockito.when(tokenService.generateVerificationToken(anyString())).thenReturn("ver-token");

        assertDoesNotThrow(() -> authenticationService.resendVerificationEmail(req));
    }

    @Test
    void resendVerificationEmail_cooldown_fail() {
        ResendVerificationRequest req = ResendVerificationRequest.builder()
                .email("john@example.com")
                .build();

        Mockito.when(tokenService.hasResendCooldown(anyString())).thenReturn(true);

        AppException exception = assertThrows(AppException.class, () -> authenticationService.resendVerificationEmail(req));
        assertEquals(ErrorCode.TOO_MANY_REQUESTS.getCode(), exception.getErrorCode().getCode());
    }
}