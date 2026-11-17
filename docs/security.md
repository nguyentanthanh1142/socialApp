# Social App Security Documentation

## Overview

This document describes the security architecture, authentication flows, authorization mechanisms, and identified security vulnerabilities in the social-app microservices system.

---

## 1. Registration Flow

### 1.1 Registration Endpoint

**Endpoint:** `POST /api/v1/identity/auth/registration`

**Controller:** `AuthenticationController.createUser()`

**Service:** `AuthenticationService.createUser()`

**Request Validation:**
- `@NotBlank` for email, username, password
- `@Email` validation for email
- `@Size(min=5)` for username
- `@Size(min=7)` for password

**Flow:**

1. **Client** sends `UserCreationRequest` with email, username, password
2. **Identity-service** validates input using Jakarta validation
3. **UserService** creates user with BCrypt password encoding (strength: 10)
4. Default role: `ROLE_USER` assigned
5. User status: `ACTIVE` but `emailVerified = false`
6. **TokenService** generates email verification token (UUID)
7. Verification token stored in Redis with keys:
   - `verify:token:{token}` → `{userId}` (expires in 15 minutes)
   - `verify:user:{userId}` → `{token}` (expires in 15 minutes)
8. **Kafka event** `user-creation` published to trigger profile creation in profile-service
9. **Response:** User details returned (excluding password)

**Email Verification Flow:**

1. User clicks verification link: `GET /auth/verify?token={token}`
2. **TokenService** verifies token from Redis
3. User's `emailVerified` set to `true`
4. Verification token invalidated (deleted from Redis)
5. User redirected to frontend with success/error status

**Resend Verification:**

- **Endpoint:** `POST /api/v1/identity/auth/resend-verification`
- **Cooldown:** 60 seconds per email (stored in Redis: `resend_cooldown:{email}`)
- New token generated and sent via Kafka to notification-service

---

## 2. Login Flow

### 2.1 Login Endpoint

**Endpoint:** `POST /api/v1/identity/auth/token`

**Controller:** `AuthenticationController.authenticated()`

**Service:** `AuthenticationService.authenticated()`

**Request:** `AuthenticationRequest` (username, password)
- **Note:** No validation annotations on this DTO

**Flow:**

1. **Identity-service** receives username/password
2. User looked up by username or email: `userRepository.findByUsernameOrEmail()`
3. Password verified using BCrypt: `passwordEncoder.matches(request.getPassword(), user.getPassword())`
4. **Status checks:**
   - If `UserStatus.BANNED` → throw `USER_BANNED`
   - If `!emailVerified` → throw `EMAIL_NOT_VERIFIED`
5. **JWT token generated** (see Section 3)
6. **Response:** `AuthenticationResponse` with token, authenticated status, isFirstLogin flag

---

## 3. JWT Token Implementation

### 3.1 Token Generation

**Algorithm:** HS512 (HMAC-SHA-512)

**Signer Key:** Configured via `${jwt.signerKey}` (environment variable)

**Token Structure (Nimbus JOSE + JWT):**

```java
JWSHeader header = new JWSHeader(JWSAlgorithm.HS512);
JWTClaimsSet claims = new JWTClaimsSet.Builder()
    .subject(user.getId())           // User ID as subject
    .issuer("ntt.com")
    .issueTime(Date.from(now))
    .expirationTime(Date.from(now + validDuration))
    .jwtID(UUID.randomUUID().toString())  // JTI for token invalidation
    .claim("scope", buildScope(user))      // Roles and permissions
    .build();
```

**Scope/Authorities Format:**
```
ROLE_USER PERMISSION_POST_CREATE PERMISSION_POST_DELETE ...
```

**Token Durations:**
- **Access Token:** Configured via `${jwt.valid-duration}` (in seconds)
- **Refresh Token:** Same token used for refresh, validated with `${jwt.refresh-duration}` (in seconds)
- **Note:** System uses single token pattern, not separate access/refresh tokens

### 3.2 Token Storage

**Client-Side:**
- Tokens stored in client application (likely localStorage or cookies)
- Not explicitly managed by backend

**Server-Side:**
- **Invalidated tokens** stored in MySQL table `invalidated_token`
  - Columns: `id` (JTI), `expiry_time`
  - Used for logout and token refresh to blacklist tokens
- **Verification tokens** stored in Redis (for email verification)
  - Key: `verify:token:{token}` → `{userId}`
  - Key: `verify:user:{userId}` → `{token}`
  - TTL: 15 minutes

### 3.3 Token Verification

**Identity-service (`CustomerJwtDecoder`):**
1. Parses JWT using `SignedJWT.parse(token)`
2. **Does NOT verify signature** in decoder (only parses)
3. Signature verification happens in `AuthenticationService.verifyToken()`

**AuthenticationService.verifyToken():**
1. Creates `MACVerifier` with signer key
2. Verifies signature: `signedJWT.verify(verifier)`
3. Checks expiration time
4. Checks if token is in `invalidated_token` table (blacklist)
5. Returns `SignedJWT` if valid

**Gateway Authentication:**
1. Extracts token from `Authorization: Bearer {token}` header
2. Falls back to `ADMIN_TOKEN` cookie for admin panel
3. Calls identity-service `/auth/introspect` endpoint
4. Identity-service validates token and returns validity + userId
5. Gateway allows request if token valid

### 3.4 Token Refresh

**Endpoint:** `POST /api/v1/identity/auth/refresh`

**Flow:**
1. Client sends existing token in request body
2. Token verified with refresh duration (longer than access duration)
3. Old token's JTI added to `invalidated_token` table
4. New token generated for same user
5. New token returned to client

**Logout Flow:**
1. Client sends token to `/auth/logout`
2. Token verified
3. JTI added to `invalidated_token` table
4. Token cannot be used again

---

## 4. OAuth2 Implementation

### 4.1 Google OAuth Integration

**Provider:** Google OAuth 2.0

**Endpoint:** `POST /api/v1/identity/auth/outbound/authentication?code={code}`

**Flow:**

1. **Frontend** redirects user to Google OAuth consent screen
2. User authorizes app
3. Google redirects back with authorization code
4. Frontend sends code to backend
5. **Identity-service** exchanges code for access token:
   - Calls Google token endpoint via `OutboundIdentityClient`
   - Uses `${outbound.identity.client-id}` and `${outbound.identity.client-secret}`
   - Grant type: `authorization_code`
6. **Identity-service** fetches user info via `OutboundUserClient`:
   - Calls Google userinfo endpoint with access token
   - Retrieves: email, given_name, family_name, picture
7. **User lookup:**
   - Search for existing user by email
   - If not found, create new user:
     - Username: email prefix (before @)
     - Email verified: `true`
     - Status: `ACTIVE`
     - Role: `ROLE_USER`
     - isFirstLogin: `true`
8. **Profile creation:**
   - Calls `profile-service` via Feign to create profile
   - Includes: userId, email, firstname, lastname, avatar, username
9. **JWT token generated** for user
10. Token returned to frontend

**OAuth Configuration (Environment Variables):**
- `outbound.identity.client-id` - Google OAuth client ID
- `outbound.identity.client-secret` - Google OAuth client secret
- `outbound.identity.redirect-url` - OAuth redirect URI

---

## 5. Gateway Token Authentication

### 5.1 Authentication Filter

**Class:** `AuthenticationFilter` (implements `GlobalFilter`)

**Order:** -1 (executes before other filters)

**Public Endpoints (No Authentication Required):**
```
/identity/auth/.*
/identity/users/registration
/file/media/download/.*
/admin/login
/admin/css/.*
/admin/webjars/.*
/admin/auth/.*
/.*/v3/api-docs.*
/.*/swagger-ui/.*
/.*/swagger-ui.html
```

**Authentication Flow:**

1. **Request arrives** at gateway
2. **Check if public endpoint** → If yes, allow request
3. **Extract token:**
   - First: From `Authorization: Bearer {token}` header
   - Fallback: From `ADMIN_TOKEN` cookie (for admin panel)
4. **If no token** → Return 401 Unauthorized
5. **Call identity-service** `/auth/introspect` with token
6. **Identity-service** validates:
   - Signature verification
   - Expiration check
   - Blacklist check (invalidated_token table)
7. **If valid** → Allow request to proceed to downstream service
8. **If invalid** → Return 401 Unauthorized

**Token Propagation:**

- **Feign clients** use `AuthenticationRequestInterceptor`
- Interceptor extracts `Authorization` header from incoming request
- Adds same header to outgoing Feign requests
- This enables service-to-service authentication

**Note:** Gateway does NOT verify JWT signature itself - delegates to identity-service

---

## 6. Role-Based Authorization

### 6.1 Role System

**Roles:**
- `ROLE_USER` - Default role for regular users
- `ROLE_ADMIN` - Administrator role

**Permissions:**
- Granular permissions assigned to roles
- Example: `PERMISSION_POST_CREATE`, `PERMISSION_POST_DELETE`
- Stored in database with many-to-many relationship

### 6.2 Authorization Implementation

**Method-Level Security:**
- Enabled via `@EnableMethodSecurity` in `SecurityConfig`
- Uses `@PreAuthorize` annotations on service methods

**Examples:**

**Identity-service (UserService):**
```java
@PreAuthorize("hasRole('ADMIN')")
public List<UserResponse> getUsers()

@PreAuthorize("hasRole('ADMIN')")
public UserResponse updateUserStatus(String userId, UserStatusUpdateRequest request)

@PreAuthorize("hasRole('ADMIN')")
public void deleteUser(String userId)
```

**Admin-service:**
```java
@PreAuthorize("hasRole('ADMIN')")
public PageResponse<AdminUserResponse> getUsers(int page, int size)

@PreAuthorize("hasRole('ADMIN')")
public AdminUserResponse banUser(String userId)

@PreAuthorize("hasRole('ADMIN')")
public AdminUserResponse unbanUser(String userId)
```

**Post-service:**
```java
@PreAuthorize("hasRole('ADMIN')")
public PageResponse<PostResponse> getPostsForAdmin(int page, int size, boolean includeDeleted)

@PreAuthorize("hasRole('ADMIN')")
public PostResponse softDeletePost(String postId)

@PreAuthorize("hasRole('ADMIN')")
public PostStatsResponse getPostStats()
```

**Profile-service:**
```java
@PreAuthorize("hasRole('ADMIN')")
public List<UserProfileResponse> getAllProfiles()
```

### 6.3 JWT Scope to Spring Security Conversion

**Configuration:** `SecurityConfig.jwtAuthenticationConverter()`

- JWT `scope` claim contains: `ROLE_USER PERMISSION_POST_CREATE ...`
- `JwtGrantedAuthoritiesConverter` extracts authorities
- Authority prefix set to empty string (no "ROLE_" prefix added)
- Spring Security matches against `hasRole('ADMIN')` → looks for `ROLE_ADMIN` in authorities

### 6.4 Security Configuration (Identity-service)

**Public Endpoints:**
- POST: `/auth/registration`, `/auth/token`, `/auth/introspect`, `/auth/logout`, `/auth/refresh`, `/auth/outbound/authentication`, `/auth/resend-verification`
- GET: `/auth/verify`
- Swagger: `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`
- Actuator: `/actuator/**`, `/identity/actuator/**`

**All other endpoints:** Require authentication

**CSRF:** Disabled

**Authentication Entry Point:** `JwtAuthenticationEntryPoint` (returns 401 on auth failure)

---

## 7. CORS Configuration

### 7.1 Gateway CORS

**Configuration:** `application.yaml` → `spring.cloud.gateway.globalcors`

**Allowed Origins:**
- `http://localhost:3000`
- `https://social.thanhbuilds.me`

**Allowed Methods:**
- GET, POST, PUT, DELETE, OPTIONS, PATCH

**Allowed Headers:** `*` (all headers)

**Allow Credentials:** `true`

**Max Age:** 3600 seconds (1 hour)

**Applies to:** All paths `'[/**]'`

### 7.2 Service-Level CORS

- Individual services may have their own CORS configurations
- Not explicitly reviewed in this analysis
- Gateway handles CORS for most use cases

---

## 8. Security Vulnerabilities

### 8.1 Critical Vulnerabilities

#### 1. **JWT Decoder Does Not Verify Signature**

**Location:** `CustomerJwtDecoder.decode()`

**Issue:**
```java
@Override
public Jwt decode(String token) throws JwtException {
    SignedJWT signedJWT = SignedJWT.parse(token);
    // No signature verification here!
    return new Jwt(token, ...);
}
```

**Impact:**
- Anyone can forge a JWT with any claims
- Gateway and services trust the decoder without verification
- Signature verification only happens in `AuthenticationService.verifyToken()`
- Gateway's introspect call may bypass verification if decoder is used elsewhere

**Recommendation:**
- Add signature verification in `CustomerJwtDecoder`
- Use the same `MACVerifier` logic as in `AuthenticationService`

#### 2. **No Input Validation on Login Request**

**Location:** `AuthenticationRequest.java`

**Issue:**
```java
public class AuthenticationRequest {
    String username;  // No @NotBlank, @Size, etc.
    String password;  // No @NotBlank, @Size, etc.
}
```

**Impact:**
- Empty strings can be sent
- No length limits on username/password
- Potential for brute force without rate limiting
- No format validation

**Recommendation:**
- Add `@NotBlank`, `@Size` annotations
- Add rate limiting on login endpoint

#### 3. **Secret Keys in Environment Variables (Potential Exposure)**

**Location:** Configuration files, environment variables

**Issue:**
- `jwt.signerKey` - JWT signing key
- `outbound.identity.client-secret` - OAuth client secret
- Database passwords
- Redis passwords

**Impact:**
- If `.env` file committed to git (currently in .gitignore)
- Environment variables may be logged in error messages
- Secrets visible in process listing
- Docker secrets not used

**Recommendation:**
- Use Docker secrets or vault for sensitive data
- Ensure .gitignore properly configured
- Use secret management service (HashiCorp Vault, AWS Secrets Manager)

#### 4. **Token in Cookie for Admin Panel**

**Location:** `AuthenticationFilter.java` line 74-79

**Issue:**
```java
if (token == null && exchange.getRequest().getCookies().containsKey("ADMIN_TOKEN")) {
    var cookie = exchange.getRequest().getCookies().getFirst("ADMIN_TOKEN");
    if (cookie != null) {
        token = cookie.getValue();
    }
}
```

**Impact:**
- JWT stored in cookie (potentially without HttpOnly/Secure flags)
- Vulnerable to XSS if cookie not HttpOnly
- Vulnerable to MITM if cookie not Secure
- CSRF risk if no SameSite attribute

**Recommendation:**
- Use HttpOnly, Secure, SameSite=Strict cookies
- Or use Authorization header instead of cookies
- Implement CSRF protection

### 8.2 High Severity Vulnerabilities

#### 5. **No Rate Limiting on Authentication Endpoints**

**Locations:**
- `/auth/token` (login)
- `/auth/registration` (signup)
- `/auth/resend-verification`

**Impact:**
- Brute force attacks on passwords
- Account enumeration via registration
- Email spam via resend verification
- DoS attacks

**Recommendation:**
- Implement rate limiting (e.g., Spring Cloud Gateway rate limiter)
- Use Redis for distributed rate limiting
- Add CAPTCHA for repeated failures

#### 6. **Public Actuator Endpoints**

**Location:** `SecurityConfig.java` line 35-38

**Issue:**
```java
private static final String[] actuatorEndpoints = {
    "/actuator/**",
    "/identity/actuator/**"
};
```

**Impact:**
- Actuator endpoints expose sensitive information
- Health checks may leak system info
- No authentication required for actuator

**Recommendation:**
- Restrict actuator to internal network
- Add authentication for actuator endpoints
- Disable sensitive actuators (env, beans, etc.)

#### 7. **Email Verification Token Reuse Possible**

**Location:** `TokenService.generateVerificationToken()`

**Issue:**
- Old tokens revoked when new one generated
- But if user has multiple old tokens, only one revoked
- No check for concurrent verification attempts

**Impact:**
- Potential token reuse if timing attack
- Race condition in token generation

**Recommendation:**
- Use single-use tokens with immediate invalidation
- Add transaction for token generation/revocation

#### 8. **OAuth Username Generation Collision**

**Location:** `AuthenticationService.outboundAuthentication()` line 266

**Issue:**
```java
String generatedUsername = userInfo.getEmail().split("@")[0];
```

**Impact:**
- Multiple users with same email prefix will collide
- No collision handling shown
- Could cause account takeover or data leakage

**Recommendation:**
- Add random suffix to username
- Check for existing username before creation
- Use full email or UUID-based username

### 8.3 Medium Severity Vulnerabilities

#### 9. **Weak Password Policy**

**Location:** `UserCreationRequest.java`

**Issue:**
```java
@Size(min = 7, message = "PASSWORD_INVALID")
String password;
```

**Impact:**
- Only 7 character minimum
- No complexity requirements (uppercase, numbers, special chars)
- "password123" would pass validation

**Recommendation:**
- Increase minimum to 12 characters
- Add complexity requirements
- Use password strength library (Passay)

#### 10. **No Account Lockout Mechanism**

**Location:** `AuthenticationService.authenticated()`

**Issue:**
- Failed login attempts not tracked
- No account lockout after N failed attempts
- No delay on failed login

**Impact:**
- Brute force attacks easier
- No protection against credential stuffing

**Recommendation:**
- Track failed attempts in Redis
- Lock account after 5-10 failed attempts
- Add exponential backoff

#### 11. **CORS Allows All Headers**

**Location:** Gateway CORS configuration

**Issue:**
```yaml
allowed-headers: "*"
```

**Impact:**
- Allows any header to be sent
- Potential for header injection attacks
- Overly permissive

**Recommendation:**
- Specify allowed headers explicitly
- Use: `Authorization`, `Content-Type`, `X-Requested-With`

#### 12. **No CSRF Protection**

**Location:** `SecurityConfig.java`

**Issue:**
```java
httpSecurity.csrf(AbstractHttpConfigurer::disable);
```

**Impact:**
- CSRF attacks possible on state-changing operations
- Especially risky if using cookie-based auth

**Recommendation:**
- Enable CSRF for cookie-based auth
- Use CSRF tokens for state-changing operations
- Or use double-submit cookie pattern

#### 13. **Token Logging in Production**

**Location:** `AuthenticationFilter.java` line 70, 78

**Issue:**
```java
log.info("token from header: " + token);
log.info("token from cookie: " + token);
```

**Impact:**
- JWT tokens logged in application logs
- Logs may be accessible to unauthorized personnel
- Token leakage in log aggregation systems

**Recommendation:**
- Remove token logging
- Or log only first few characters for debugging
- Ensure logs are not exposed

#### 14. **Missing Authorization on Some Endpoints**

**Location:** Various controllers

**Issue:**
- Some endpoints may lack `@PreAuthorize` annotations
- Rely on path-based security only
- No method-level security check

**Impact:**
- Users may access endpoints they shouldn't
- Potential privilege escalation

**Recommendation:**
- Audit all endpoints for authorization
- Add `@PreAuthorize` to all sensitive operations
- Use security testing tools (OWASP ZAP)

#### 15. **No Input Sanitization**

**Location:** Various DTOs and services

**Issue:**
- No XSS protection on user input
- No SQL injection protection (if using raw queries)
- No command injection protection

**Impact:**
- XSS attacks via user-generated content
- Potential injection attacks
- Data corruption

**Recommendation:**
- Use parameterized queries (already using JPA)
- Sanitize HTML content
- Use Content Security Policy headers

### 8.4 Low Severity Vulnerabilities

#### 16. **Hardcoded Issuer in JWT**

**Location:** `AuthenticationService.generateToken()` line 213

**Issue:**
```java
.issuer("ntt.com")
```

**Impact:**
- Issuer should be configurable
- May cause issues in multi-environment setup

**Recommendation:**
- Move to configuration: `${jwt.issuer}`

#### 17. **No Token Revocation for All Sessions**

**Location:** Logout implementation

**Issue:**
- Only single token invalidated on logout
- User may have multiple valid tokens
- No "logout all devices" feature

**Impact:**
- Compromised token remains valid until expiration
- No way to revoke all user sessions

**Recommendation:**
- Add user-level token version
- Increment version on password change
- Add "logout all" endpoint

#### 18. **Email Verification Link Not HTTPS Enforced**

**Location:** `AuthenticationController.verifyEmail()`

**Issue:**
- Redirects to frontend without checking protocol
- Link could be intercepted

**Impact:**
- Man-in-the-middle attacks on verification links

**Recommendation:**
- Enforce HTTPS on verification endpoint
- Use HSTS headers

#### 19. **No Security Headers**

**Location:** Global configuration

**Issue:**
- Missing security headers:
  - X-Content-Type-Options
  - X-Frame-Options
  - X-XSS-Protection
  - Content-Security-Policy
  - Strict-Transport-Security

**Impact:**
- Increased attack surface
- Vulnerable to clickjacking, XSS, etc.

**Recommendation:**
- Add security headers via Gateway filter
- Use Spring Security headers configuration

#### 20. **Database Connection String Exposure**

**Location:** Environment variables, docker-compose

**Issue:**
- Database credentials in environment variables
- May be visible in container inspection

**Impact:**
- Credential exposure if container compromised

**Recommendation:**
- Use Docker secrets
- Rotate credentials regularly
- Use least-privilege database users

---

## 9. Security Best Practices Recommendations

### 9.1 Immediate Actions (Critical)

1. **Fix JWT signature verification** in `CustomerJwtDecoder`
2. **Add input validation** to `AuthenticationRequest`
3. **Implement rate limiting** on auth endpoints
4. **Secure admin token cookie** with HttpOnly, Secure, SameSite
5. **Restrict actuator endpoints** to internal network

### 9.2 Short-term Actions (High Priority)

6. **Implement account lockout** mechanism
7. **Strengthen password policy**
8. **Add CSRF protection** for cookie-based auth
9. **Remove token logging** from production
10. **Add security headers** via Gateway

### 9.3 Medium-term Actions (Medium Priority)

11. **Implement secret management** (Vault/Docker secrets)
12. **Add comprehensive authorization audit**
13. **Implement input sanitization** for XSS
14. **Add "logout all devices"** feature
15. **Fix OAuth username collision** issue

### 9.4 Long-term Actions (Low Priority)

16. **Implement MFA** for sensitive operations
17. **Add security monitoring and alerting**
18. **Conduct penetration testing**
19. **Implement security logging and audit trails**
20. **Add API security testing** to CI/CD

---

## 10. Compliance Considerations

### 10.1 GDPR Compliance

- User data stored across multiple services
- Need data deletion capability (right to be forgotten)
- Consent management for OAuth
- Data portability features needed

### 10.2 OWASP Top 10 Coverage

| Risk | Status | Notes |
|------|--------|-------|
| A01: Broken Access Control | ⚠️ Partial | Some endpoints lack authorization |
| A02: Cryptographic Failures | ⚠️ Partial | JWT signature issue, weak password policy |
| A03: Injection | ✅ Good | Using JPA with parameterized queries |
| A04: Insecure Design | ⚠️ Partial | No rate limiting, weak auth flow |
| A05: Security Misconfiguration | ⚠️ Partial | Actuator exposed, CORS too permissive |
| A06: Vulnerable Components | ✅ Good | Dependencies managed via Maven |
| A07: Auth Failures | ⚠️ Partial | No account lockout, weak password policy |
| A08: Data Integrity | ✅ Good | JWT signed, database constraints |
| A09: Logging Failures | ⚠️ Partial | Tokens logged in production |
| A10: SSRF | ✅ Good | No external URL fetching by users |

---

## 11. Security Testing Recommendations

### 11.1 Automated Testing

- **SAST:** Use SonarQube, Checkmarx for code analysis
- **DAST:** Use OWASP ZAP, Burp Suite for runtime testing
- **Dependency Scanning:** Use OWASP Dependency-Check, Snyk
- **Secret Scanning:** Use Gitleaks, TruffleHog

### 11.2 Manual Testing

- Penetration testing by security professionals
- Social engineering testing
- Physical security assessment (if applicable)

### 11.3 Continuous Security

- Integrate security scans in CI/CD pipeline
- Automated security regression testing
- Regular security audits and reviews

---

## 12. Incident Response Plan

### 12.1 Security Incident Categories

1. **Credential Compromise** - Password/leaked tokens
2. **Data Breach** - Unauthorized data access
3. **DoS Attack** - Service disruption
4. **Malware** - System compromise
5. **Social Engineering** - Phishing, etc.

### 12.2 Response Steps

1. **Detect** - Monitoring and alerting
2. **Contain** - Isolate affected systems
3. **Eradicate** - Remove threat
4. **Recover** - Restore systems
5. **Lessons Learned** - Post-incident review

---

## 13. Contact and Resources

### 13.1 Security Team Contact

- Security Lead: [TBD]
- Incident Response: [TBD]
- Security Questions: [TBD]

### 13.2 Resources

- [OWASP Top 10](https://owasp.org/www-project-top-ten/)
- [Spring Security Reference](https://docs.spring.io/spring-security/reference/)
- [JWT Best Practices](https://tools.ietf.org/html/rfc8725)
- [CORS Security](https://developer.mozilla.org/en-US/docs/Web/HTTP/CORS)

---

**Document Version:** 1.0  
**Last Updated:** 2026-10-08  
**Next Review:** 2026-11-08
