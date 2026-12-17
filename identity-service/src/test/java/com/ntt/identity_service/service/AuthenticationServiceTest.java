package com.ntt.identity_service.service;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.ntt.common_lib.exception.AppException;
import com.ntt.common_web.exception.CommonErrorCode;
import com.ntt.identity_service.dto.request.AuthenticationRequest;
import com.ntt.identity_service.dto.request.ExchangeTokenRequest;
import com.ntt.identity_service.dto.request.IntrospectRequest;
import com.ntt.identity_service.dto.request.LogoutRequest;
import com.ntt.identity_service.dto.request.RefreshRequest;
import com.ntt.identity_service.dto.request.ResendVerificationRequest;
import com.ntt.identity_service.dto.response.*;
import com.ntt.identity_service.entity.Role;
import com.ntt.identity_service.entity.User;
import com.ntt.identity_service.enums.UserStatus;
import com.ntt.identity_service.exception.IdentityErrorCode;
import com.ntt.identity_service.mapper.UserMapper;
import com.ntt.identity_service.repository.InvalidatedTokenRepository;
import com.ntt.identity_service.repository.UserRepository;
import com.ntt.identity_service.repository.httpClient.OutboundIdentityClient;
import com.ntt.identity_service.repository.httpClient.OutboundUserClient;
import com.ntt.identity_service.repository.httpClient.ProfileClient;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;

@SpringBootTest
@ActiveProfiles("test")
class AuthenticationServiceTest {

    @Autowired
    AuthenticationService authenticationService;

    @Value("${jwt.signerKey}")
    private String signerKey;

    @MockBean
    UserRepository userRepository;

    @MockBean
    InvalidatedTokenRepository invalidatedTokenRepository;

    @MockBean
    StringRedisTemplate stringRedisTemplate;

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

    private RSAKey rsaKey;
    private Clock clock;
    private User user;
    private AuthenticationRequest request;
    private String validTokenStr;

    @BeforeEach
    void setUp() throws Exception {
        rsaKey = new RSAKeyGenerator(2048)
                .keyID("test-rsa-key-id")
                .generate();
        clock = Clock.fixed(Instant.now(), ZoneOffset.UTC);

        ValueOperations<String, String> valueOps = Mockito.mock(ValueOperations.class);
        SetOperations<String, String> setOps = Mockito.mock(SetOperations.class);
        Mockito.lenient().when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
        Mockito.lenient().when(stringRedisTemplate.opsForSet()).thenReturn(setOps);
        Mockito.lenient().when(stringRedisTemplate.hasKey(anyString())).thenReturn(false);

        ReflectionTestUtils.setField(authenticationService, "rsaSigningKey", rsaKey);
        ReflectionTestUtils.setField(authenticationService, "clock", clock);
        ReflectionTestUtils.setField(authenticationService, "signerKey", signerKey);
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

        Instant now = Instant.now(clock);
        JWTClaimsSet claimsSet = new JWTClaimsSet.Builder()
                .subject("user-id-123")
                .issuer("ntt.com")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(3600)))
                .jwtID(UUID.randomUUID().toString())
                .claim("token_type", "access")
                .claim("family_id", "family-test-1")
                .build();

        validTokenStr = signTestJwt(rsaKey, claimsSet);
    }

    private String signTestJwt(RSAKey signingKey, JWTClaimsSet claimsSet) throws Exception {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID(signingKey.getKeyID())
                .build();
        SignedJWT signedJWT = new SignedJWT(header, claimsSet);
        signedJWT.sign(new RSASSASigner(signingKey));
        return signedJWT.serialize();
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
        assertEquals(IdentityErrorCode.USER_NOT_EXISTED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    void authenticated_wrongPassword_fail() {
        AuthenticationRequest wrongReq = AuthenticationRequest.builder()
                .username("john_doe")
                .password("wrongpassword")
                .build();

        Mockito.when(userRepository.findByUsernameOrEmail(anyString())).thenReturn(Optional.of(user));

        AppException exception = assertThrows(AppException.class, () -> authenticationService.authenticated(wrongReq));
        assertEquals(CommonErrorCode.UNAUTHENTICATED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    void authenticated_userBanned_fail() {
        user.setStatus(UserStatus.BANNED);
        Mockito.when(userRepository.findByUsernameOrEmail(anyString())).thenReturn(Optional.of(user));

        AppException exception = assertThrows(AppException.class, () -> authenticationService.authenticated(request));
        assertEquals(IdentityErrorCode.USER_BANNED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    void authenticated_emailNotVerified_fail() {
        user.setEmailVerified(false);
        Mockito.when(userRepository.findByUsernameOrEmail(anyString())).thenReturn(Optional.of(user));

        AppException exception = assertThrows(AppException.class, () -> authenticationService.authenticated(request));
        assertEquals(IdentityErrorCode.EMAIL_NOT_VERIFIED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    void introspect_invalidToken_returnsFalse() throws Exception {
        Instant now = Instant.now(clock);
        JWTClaimsSet claimsSet = new JWTClaimsSet.Builder()
                .subject("user-id-123")
                .issuer("ntt.com")
                .issueTime(Date.from(now.minusSeconds(3600)))
                .expirationTime(Date.from(now.minusSeconds(1800)))
                .jwtID(UUID.randomUUID().toString())
                .claim("token_type", "access")
                .build();

        String expiredTokenStr = signTestJwt(rsaKey, claimsSet);

        IntrospectRequest introspectRequest = IntrospectRequest.builder()
                .token(expiredTokenStr)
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
        assertEquals(IdentityErrorCode.TOKEN_INVALID.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    void refreshToken_success() throws Exception {
        String userId = user.getId();
        String jti = UUID.randomUUID().toString();
        String familyId = "family-refresh-1";
        Instant now = Instant.now(clock);

        JWTClaimsSet claimsSet = new JWTClaimsSet.Builder()
                .subject(userId)
                .issuer("ntt.com")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(3600)))
                .jwtID(jti)
                .claim("token_type", "refresh")
                .claim("family_id", familyId)
                .build();

        String signedRefreshToken = signTestJwt(rsaKey, claimsSet);

        RefreshRequest refreshRequest = RefreshRequest.builder()
                .token(signedRefreshToken)
                .build();

        Mockito.when(stringRedisTemplate.opsForValue().get("rt:state:" + jti)).thenReturn("ACTIVE");
        Mockito.when(stringRedisTemplate.getExpire("rt:state:" + jti)).thenReturn(3600L);
        Mockito.when(invalidatedTokenRepository.existsById(anyString())).thenReturn(false);
        Mockito.when(userRepository.findById(userId)).thenReturn(Optional.of(user));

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
        assertEquals(IdentityErrorCode.TOO_MANY_REQUESTS.getCode(), exception.getErrorCode().getCode());
    }
}