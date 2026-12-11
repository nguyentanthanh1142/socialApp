package com.ntt.identity_service.configuration;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

@Component
public class CustomerJwtDecoder implements JwtDecoder {
    private final String signerKey;
    private final Clock clock;

    public CustomerJwtDecoder(
            @Value("${jwt.signerKey}") String signerKey,
            Clock clock
    ) {
        this.signerKey = signerKey;
        this.clock = clock;
    }

    @PostConstruct
    void validateKey() {
        Assert.hasText(signerKey, "jwt.signerKey must not be empty");
    }

    @Override
    public Jwt decode(String token) throws JwtException {
        try {
            SignedJWT signedJWT = SignedJWT.parse(token);

            JWSVerifier verifier = new MACVerifier(signerKey.getBytes(StandardCharsets.UTF_8));
            if (!signedJWT.verify(verifier)) {
                throw new BadJwtException("Invalid JWT signature");
            }

            JWTClaimsSet claimsSet = signedJWT.getJWTClaimsSet();
            Instant now = Instant.now(clock);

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
