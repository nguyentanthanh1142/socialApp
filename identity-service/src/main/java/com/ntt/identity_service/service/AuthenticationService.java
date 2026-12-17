package com.ntt.identity_service.service;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.ntt.common_lib.event.UserCreationEvent;
import com.ntt.common_lib.exception.AppException;
import com.ntt.common_web.exception.CommonErrorCode;
import com.ntt.event.dto.NotificationEvent;
import com.ntt.identity_service.constant.PredefindRole;
import com.ntt.identity_service.dto.request.AuthenticationRequest;
import com.ntt.identity_service.dto.request.ExchangeTokenRequest;
import com.ntt.identity_service.dto.request.IntrospectRequest;
import com.ntt.identity_service.dto.request.LogoutRequest;
import com.ntt.identity_service.dto.request.ProfileCreationRequest;
import com.ntt.identity_service.dto.request.RefreshRequest;
import com.ntt.identity_service.dto.request.ResendVerificationRequest;
import com.ntt.identity_service.dto.request.UserCreationRequest;
import com.ntt.identity_service.dto.response.AuthCheckResponse;
import com.ntt.identity_service.dto.response.AuthenticationResponse;
import com.ntt.identity_service.dto.response.IntrospectResponse;
import com.ntt.identity_service.dto.response.UserResponse;
import com.ntt.identity_service.dto.response.VerifyEmailResponse;
import com.ntt.identity_service.entity.InvalidatedToken;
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
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.Year;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AuthenticationService {

    private static final String TOKEN_TYPE_ACCESS = "access";
    private static final String TOKEN_TYPE_REFRESH = "refresh";
    private static final String KEY_REVOKED_JTI = "revoked:jti:";
    private static final String KEY_RT_STATE = "rt:state:";
    private static final String KEY_RT_FAMILY = "rt:family:";

    UserRepository userRepository;
    InvalidatedTokenRepository invalidatedTokenRepository;
    StringRedisTemplate stringRedisTemplate;
    OutboundIdentityClient outboundIdentityClient;
    OutboundUserClient outboundUserClient;
    ProfileClient profileClient;
    TokenService tokenService;
    UserService userService;
    UserMapper userMapper;
    KafkaTemplate<String, Object> kafkaTemplate;
    PasswordEncoder passwordEncoder;

    RSAKey rsaSigningKey;
    Clock clock;

    @NonFinal
    @Value("${jwt.signerKey}")
    protected String signerKey;

    @NonFinal
    @Value("${jwt.valid-duration}")
    protected long validDuration;

    @NonFinal
    @Value("${jwt.refresh-duration}")
    protected long refreshDuration;

    @NonFinal
    @Value("${outbound.identity.client-id}")
    protected String outboundClientId;

    @NonFinal
    @Value("${outbound.identity.client-secret}")
    protected String outboundClientSecret;

    @NonFinal
    @Value("${outbound.identity.redirect-url}")
    protected String redirectUrl;

    @NonFinal
    @Value("${app.verify.url}")
    protected String verifyEmailUrl;

    @NonFinal
    @Value("${app.seeder.secret-key:my-seeder-secret-key}")
    protected String seederKeyConfig;

    protected static final String GRANT_TYPE = "authorization_code";

    public IntrospectResponse introspect(IntrospectRequest request) throws JOSEException, ParseException {
        var token = request.getToken();
        boolean isValid = true;
        SignedJWT signedJWT = null;
        try {
            signedJWT = verifyToken(token, false);
        } catch (AppException e) {
            isValid = false;
        }

        String userId = null;
        if (isValid && signedJWT != null && signedJWT.getJWTClaimsSet() != null) {
            userId = signedJWT.getJWTClaimsSet().getSubject();
        }

        return IntrospectResponse.builder()
                .valid(isValid)
                .userId(userId)
                .build();
    }

    public AuthenticationResponse authenticated(AuthenticationRequest request) {
        var user = userRepository
                .findByUsernameOrEmail(request.getUsername())
                .orElseThrow(() -> new AppException(IdentityErrorCode.USER_NOT_EXISTED));

        boolean authenticated = passwordEncoder.matches(request.getPassword(), user.getPassword());
        if (!authenticated) {
            throw new AppException(CommonErrorCode.UNAUTHENTICATED);
        }

        if (user.getStatus() == UserStatus.BANNED) {
            throw new AppException(IdentityErrorCode.USER_BANNED);
        }

        if (!user.isEmailVerified()) {
            throw new AppException(IdentityErrorCode.EMAIL_NOT_VERIFIED);
        }

        String familyId = UUID.randomUUID().toString();
        return issueTokenPair(user, familyId);
    }

    public void logout(LogoutRequest request) throws ParseException, JOSEException {
        try {
            var signToken = verifyToken(request.getToken(), false);
            JWTClaimsSet claims = signToken.getJWTClaimsSet();
            String jti = claims.getJWTID();
            Date expirationDate = claims.getExpirationTime();
            String familyId = claims.getStringClaim("family_id");

            if (jti != null && expirationDate != null) {
                revokeJti(jti, expirationDate.toInstant());
                invalidatedTokenRepository.save(InvalidatedToken.builder()
                        .id(jti)
                        .expiryTime(expirationDate)
                        .build());
            }
            if (familyId != null && !familyId.isBlank()) {
                revokeFamily(familyId);
            }
        } catch (AppException e) {
            log.info("Logout token skipped: {}", e.getErrorCode());
        }
    }

    public UserResponse seedUser(String seederKey, UserCreationRequest request) {
        if (!seederKeyConfig.equals(seederKey)) {
            throw new AppException(CommonErrorCode.UNAUTHORIZED);
        }

        User user = userService.seedUser(request);
        sendUserCreationEvent(user);
        return userMapper.toUserResponse(user);
    }

    public AuthenticationResponse refreshToken(RefreshRequest request) throws ParseException, JOSEException {
        var signJWT = verifyToken(request.getToken(), true);
        JWTClaimsSet claims = signJWT.getJWTClaimsSet();

        String jti = claims.getJWTID();
        String familyId = claims.getStringClaim("family_id");
        String subject = claims.getSubject();

        if (jti == null || jti.isBlank() || familyId == null || familyId.isBlank()
                || subject == null || subject.isBlank()) {
            throw new AppException(CommonErrorCode.UNAUTHENTICATED);
        }

        String stateKey = KEY_RT_STATE + jti;
        String state = stringRedisTemplate.opsForValue().get(stateKey);

        // Reuse detection: refresh token đã từng được xoay vòng nhưng lại bị dùng lại
        if ("USED".equals(state)) {
            log.warn("Refresh token reuse detected! Revoking familyId={}", familyId);
            revokeFamily(familyId);
            throw new AppException(CommonErrorCode.UNAUTHENTICATED);
        }

        if (!"ACTIVE".equals(state)) {
            throw new AppException(CommonErrorCode.UNAUTHENTICATED);
        }

        // Đánh dấu refresh token cũ là USED (giữ TTL để phát hiện replay)
        Long currentTtlSeconds = stringRedisTemplate.getExpire(stateKey);
        Duration remainingTtl = (currentTtlSeconds != null && currentTtlSeconds > 0)
                ? Duration.ofSeconds(currentTtlSeconds)
                : Duration.ofSeconds(refreshDuration);
        stringRedisTemplate.opsForValue().set(stateKey, "USED", remainingTtl);

        var user = userRepository
                .findById(subject)
                .orElseThrow(() -> new AppException(CommonErrorCode.UNAUTHENTICATED));

        if (user.getStatus() == UserStatus.BANNED) {
            revokeFamily(familyId);
            throw new AppException(IdentityErrorCode.USER_BANNED);
        }

        return issueTokenPair(user, familyId);
    }

    private AuthenticationResponse issueTokenPair(User user, String familyId) {
        Instant now = Instant.now(clock);

        String accessJti = UUID.randomUUID().toString();
        String refreshJti = UUID.randomUUID().toString();

        String accessToken = signJwt(
                user,
                TOKEN_TYPE_ACCESS,
                accessJti,
                familyId,
                now,
                now.plusSeconds(validDuration)
        );

        String refreshToken = signJwt(
                user,
                TOKEN_TYPE_REFRESH,
                refreshJti,
                familyId,
                now,
                now.plusSeconds(refreshDuration)
        );

        Duration rtTtl = Duration.ofSeconds(refreshDuration);
        stringRedisTemplate.opsForValue().set(KEY_RT_STATE + refreshJti, "ACTIVE", rtTtl);
        stringRedisTemplate.opsForSet().add(KEY_RT_FAMILY + familyId, refreshJti);
        stringRedisTemplate.expire(KEY_RT_FAMILY + familyId, rtTtl);

        return AuthenticationResponse.builder()
                .token(accessToken)
                .refreshToken(refreshToken)
                .authenticated(true)
                .isFirstLogin(user.isFirstLogin())
                .build();
    }

    private void revokeJti(String jti, Instant expiresAt) {
        Instant now = Instant.now(clock);
        long remainingSeconds = Duration.between(now, expiresAt).getSeconds();
        if (remainingSeconds > 0) {
            stringRedisTemplate.opsForValue().set(
                    KEY_REVOKED_JTI + jti,
                    "1",
                    Duration.ofSeconds(remainingSeconds)
            );
        }
    }

    private void revokeFamily(String familyId) {
        String familyKey = KEY_RT_FAMILY + familyId;
        Set<String> tokenIds = stringRedisTemplate.opsForSet().members(familyKey);
        if (!CollectionUtils.isEmpty(tokenIds)) {
            Instant now = Instant.now(clock);
            Instant fallbackExpiry = now.plusSeconds(refreshDuration);
            for (String rtJti : tokenIds) {
                stringRedisTemplate.opsForValue().set(KEY_RT_STATE + rtJti, "REVOKED", Duration.ofSeconds(refreshDuration));
                revokeJti(rtJti, fallbackExpiry);
            }
        }
        stringRedisTemplate.delete(familyKey);
    }

    private SignedJWT verifyToken(String token, boolean requireRefreshToken) throws JOSEException, ParseException {
        if (token == null || token.isBlank()) {
            throw new AppException(CommonErrorCode.UNAUTHENTICATED);
        }

        JWSVerifier verifier = new RSASSAVerifier(rsaSigningKey.toRSAPublicKey());
        SignedJWT signedJWT = SignedJWT.parse(token);

        JWTClaimsSet claimsSet = signedJWT.getJWTClaimsSet();
        Date issueDate = claimsSet.getIssueTime();
        Date expirationDate = claimsSet.getExpirationTime();
        if (issueDate == null || expirationDate == null) {
            throw new AppException(CommonErrorCode.UNAUTHENTICATED);
        }

        if (!signedJWT.verify(verifier)) {
            log.warn("Invalid JWT signature for jwtId={}", claimsSet.getJWTID());
            throw new AppException(CommonErrorCode.UNAUTHENTICATED);
        }

        String tokenType = claimsSet.getStringClaim("token_type");
        if (requireRefreshToken && !TOKEN_TYPE_REFRESH.equals(tokenType)) {
            throw new AppException(CommonErrorCode.UNAUTHENTICATED);
        }
        if (!requireRefreshToken && TOKEN_TYPE_REFRESH.equals(tokenType)) {
            throw new AppException(CommonErrorCode.UNAUTHENTICATED);
        }

        Instant now = Instant.now(clock);
        if (!expirationDate.toInstant().isAfter(now)) {
            log.info("Token expired for jwtId={}", claimsSet.getJWTID());
            throw new AppException(IdentityErrorCode.TOKEN_EXPIRED);
        }

        String jti = claimsSet.getJWTID();
        if (jti != null && (Boolean.TRUE.equals(stringRedisTemplate.hasKey(KEY_REVOKED_JTI + jti))
                || invalidatedTokenRepository.existsById(jti))) {
            log.info("Token invalidated JWTID: {}", jti);
            throw new AppException(CommonErrorCode.UNAUTHENTICATED);
        }

        return signedJWT;
    }

    private String signJwt(User user, String tokenType, String jti, String familyId, Instant issuedAt, Instant expiresAt) {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID(rsaSigningKey.getKeyID())
                .build();

        JWTClaimsSet.Builder claimsBuilder = new JWTClaimsSet.Builder()
                .subject(user.getId())
                .issuer("ntt.com")
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(expiresAt))
                .jwtID(jti)
                .claim("token_type", tokenType)
                .claim("family_id", familyId);

        if (TOKEN_TYPE_ACCESS.equals(tokenType)) {
            claimsBuilder.claim("scope", buildScope(user));
        }

        SignedJWT signedJWT = new SignedJWT(header, claimsBuilder.build());
        try {
            signedJWT.sign(new RSASSASigner(rsaSigningKey));
            return signedJWT.serialize();
        } catch (JOSEException e) {
            log.error("JWT serialization failed", e);
            throw new RuntimeException(e);
        }
    }

    private String buildScope(User user) {
        StringJoiner stringJoiner = new StringJoiner(" ");

        if (!CollectionUtils.isEmpty(user.getRoles())) {
            user.getRoles().forEach(role -> {
                stringJoiner.add("ROLE_" + role.getName());
                if (!CollectionUtils.isEmpty(role.getPermissions())) {
                    role.getPermissions().forEach(permission -> stringJoiner.add(permission.getName()));
                }
            });
        }
        return stringJoiner.toString();
    }

    public AuthenticationResponse outboundAuthentication(String code) {
        var response = outboundIdentityClient.exchangeToken(ExchangeTokenRequest.builder()
                .code(code)
                .clientId(outboundClientId)
                .clientSecret(outboundClientSecret)
                .grantType(GRANT_TYPE)
                .redirectUri(redirectUrl)
                .build());

        var userInfo = outboundUserClient.exchangeToken("json", response.getAccessToken());

        User user = userRepository.findByEmail(userInfo.getEmail()).orElse(null);

        if (user == null) {
            Set<Role> roles = new HashSet<>();
            roles.add(Role.builder().name(PredefindRole.USER).build());

            String generatedUsername = userInfo.getEmail().split("@")[0];

            User newUser = User.builder()
                    .email(userInfo.getEmail())
                    .username(generatedUsername)
                    .emailVerified(true)
                    .isFirstLogin(true)
                    .roles(roles)
                    .status(UserStatus.ACTIVE)
                    .build();

            try {
                user = userRepository.saveAndFlush(newUser);

                try {
                    var profileResponse = profileClient.createProfile(ProfileCreationRequest.builder()
                            .userId(user.getId())
                            .email(userInfo.getEmail())
                            .firstName(userInfo.getGivenName())
                            .lastName(userInfo.getFamilyName())
                            .avatarUrl(userInfo.getPicture())
                            .username(generatedUsername)
                            .build());
                    log.info("Profile created response: {}", profileResponse);
                } catch (Exception e) {
                    log.warn("Failed to create profile or profile already exists: {}", e.getMessage());
                }

            } catch (DataIntegrityViolationException e) {
                log.warn("Race condition hit for email {}, fetching existing user", userInfo.getEmail());
                user = userRepository.findByEmail(userInfo.getEmail())
                        .orElseThrow(() -> new AppException(IdentityErrorCode.USER_NOT_EXISTED));
            }
        }

        return issueTokenPair(user, UUID.randomUUID().toString());
    }

    public VerifyEmailResponse verifyEmail(String token) {
        log.info("Verify Email: {}", token);
        var userId = tokenService.verifyToken(token);
        if (userId == null) throw new AppException(IdentityErrorCode.TOKEN_INVALID);
        log.info("Verified userId successfully: {}", userId);
        User user = userRepository.findById(userId).orElseThrow(() -> new AppException(IdentityErrorCode.USER_NOT_EXISTED));

        if (user.isEmailVerified()) {
            return VerifyEmailResponse.builder().verified(true).build();
        }

        user.setEmailVerified(true);
        userRepository.save(user);

        tokenService.invalidToken(token);
        return VerifyEmailResponse.builder().verified(true).build();
    }

    public AuthCheckResponse checkAuth(String userId) {
        User user = userRepository.findById(userId).orElse(null);

        if (user == null) {
            return AuthCheckResponse.builder()
                    .authenticated(false)
                    .isFirstLogin(false)
                    .build();
        }

        UserResponse userResponse = userMapper.toUserResponse(user);

        return AuthCheckResponse.builder()
                .authenticated(true)
                .isFirstLogin(user.isFirstLogin())
                .user(userResponse)
                .build();
    }

    public UserResponse createUser(UserCreationRequest request) {
        User user = userService.createUser(request);

        var token = tokenService.generateVerificationToken(user.getId());
        log.info("Verification token generated for userId: {}", user.getId());

        sendUserCreationEvent(user);
        return userMapper.toUserResponse(user);
    }

    public void resendVerificationEmail(ResendVerificationRequest request) {
        String email = request.getEmail();

        if (tokenService.hasResendCooldown(email)) {
            throw new AppException(IdentityErrorCode.TOO_MANY_REQUESTS);
        }

        var user = userRepository.findByEmail(email)
                .orElseThrow(() -> new AppException(IdentityErrorCode.USER_NOT_EXISTED));

        if (user.isEmailVerified()) {
            throw new AppException(IdentityErrorCode.EMAIL_ALREADY_VERIFIED);
        }

        var token = tokenService.generateVerificationToken(user.getId());
        tokenService.setResendCooldown(email);
        sendVerificationKafkaEvent(user, token);
    }

    private void sendVerificationKafkaEvent(User user, String token) {
        String verifyLink = verifyEmailUrl + "?token=" + token;
        Map<String, Object> params = new HashMap<>();
        params.put("username", user.getUsername());
        params.put("confirmLink", verifyLink);
        params.put("year", Year.now().getValue());
        params.put("appName", "NTT social network");

        NotificationEvent notificationEvent = NotificationEvent.builder()
                .channel("EMAIL")
                .recipient(user.getEmail())
                .subject("Welcome!")
                .params(params)
                .templateCode("welcome_email")
                .build();

        kafkaTemplate.send("notification-delivery", notificationEvent);
    }

    private void sendUserCreationEvent(User user) {
        UserCreationEvent event = UserCreationEvent.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .build();
        kafkaTemplate.send("user-creation", event);
    }
}