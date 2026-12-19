package com.ntt.identity_service.configuration;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CustomerJwtDecoder implements JwtDecoder {

    private final RSAKey rsaSigningKey;
    private final Clock clock;

    @Value("${app.security.issuer:}")
    private String expectedIssuer;

    @Override
    public Jwt decode(String token) throws JwtException {
        try {
            SignedJWT signedJWT = SignedJWT.parse(token);

            String tokenKid = signedJWT.getHeader().getKeyID();
            if (StringUtils.hasText(rsaSigningKey.getKeyID())
                    && StringUtils.hasText(tokenKid)
                    && !rsaSigningKey.getKeyID().equals(tokenKid)) {
                throw new BadJwtException("JWT key ID mismatch");
            }

            JWSVerifier verifier = new RSASSAVerifier(rsaSigningKey.toRSAPublicKey());
            if (!signedJWT.verify(verifier)) {
                throw new BadJwtException("Invalid JWT signature");
            }

            JWTClaimsSet claimsSet = signedJWT.getJWTClaimsSet();
            Instant now = Instant.now(clock);

            if (StringUtils.hasText(expectedIssuer) && !expectedIssuer.equals(claimsSet.getIssuer())) {
                throw new BadJwtException("Invalid JWT issuer");
            }

            Date notBefore = claimsSet.getNotBeforeTime();
            if (notBefore != null && now.isBefore(notBefore.toInstant())) {
                throw new BadJwtException("JWT token is not yet valid");
            }

            Date expirationTime = claimsSet.getExpirationTime();
            if (expirationTime == null || !expirationTime.toInstant().isAfter(now)) {
                throw new BadJwtException("JWT token is expired");
            }

            Instant issuedAt = claimsSet.getIssueTime() != null
                    ? claimsSet.getIssueTime().toInstant()
                    : now;

            Map<String, Object> headers = new LinkedHashMap<>(signedJWT.getHeader().toJSONObject());
            Map<String, Object> claims = new LinkedHashMap<>(claimsSet.getClaims());

            return new Jwt(
                    token,
                    issuedAt,
                    expirationTime.toInstant(),
                    headers,
                    claims
            );
        } catch (ParseException | JOSEException e) {
            throw new BadJwtException("Failed to decode or verify JWT", e);
        }
    }
}