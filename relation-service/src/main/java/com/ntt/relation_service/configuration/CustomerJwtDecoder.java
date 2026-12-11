package com.ntt.relation_service.configuration;

import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;

@Component
public class CustomerJwtDecoder implements JwtDecoder {

    @Value("${jwt.signerKey}")
    private String signerKey;

    @Value("${jwt.serviceKey:${jwt.signerKey}}")
    private String serviceKey;

    @Override
    public Jwt decode(String token) throws JwtException {
        try {
            SignedJWT signedJWT = SignedJWT.parse(token);

            boolean validSignature = verifyWithKey(signedJWT, serviceKey)
                    || verifyWithKey(signedJWT, signerKey);

            if (!validSignature) {
                throw new JwtException("Invalid JWT signature");
            }

            JWTClaimsSet claimsSet = signedJWT.getJWTClaimsSet();
            Date expirationTime = claimsSet.getExpirationTime();
            if (expirationTime == null || expirationTime.toInstant().isBefore(Instant.now())) {
                throw new JwtException("JWT token is expired");
            }

            Date issueTime = claimsSet.getIssueTime();
            Instant issuedAt = (issueTime != null) ? issueTime.toInstant() : Instant.now();

            return new Jwt(
                    token,
                    issuedAt,
                    expirationTime.toInstant(),
                    signedJWT.getHeader().toJSONObject(),
                    claimsSet.getClaims()
            );
        } catch (JwtException ex) {
            throw ex;
        } catch (ParseException ex) {
            throw new JwtException("Malformed JWT token", ex);
        } catch (Exception ex) {
            throw new JwtException("Failed to decode JWT token", ex);
        }
    }

    private boolean verifyWithKey(SignedJWT signedJWT, String secret) {
        if (secret == null || secret.isBlank()) {
            return false;
        }
        try {
            JWSVerifier verifier = new MACVerifier(secret.getBytes(StandardCharsets.UTF_8));
            return signedJWT.verify(verifier);
        } catch (Exception ex) {
            return false;
        }
    }
}