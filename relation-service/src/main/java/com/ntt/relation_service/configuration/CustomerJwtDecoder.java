package com.ntt.relation_service.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

@Component
public class CustomerJwtDecoder implements JwtDecoder {

    private final JwtDecoder delegate;

    public CustomerJwtDecoder(
            @Value("${app.security.jwt.jwk-set-uri:${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}}") String jwkSetUri,
            @Value("${app.security.jwt.issuer:ntt.com}") String expectedIssuer) {
        NimbusJwtDecoder nimbusJwtDecoder = NimbusJwtDecoder
                .withJwkSetUri(jwkSetUri)
                .jwsAlgorithms(algs -> algs.add(SignatureAlgorithm.RS256))
                .build();

        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(List.of(
                new JwtTimestampValidator(Duration.ofSeconds(30)),
                new JwtIssuerValidator(expectedIssuer)
        ));
        nimbusJwtDecoder.setJwtValidator(validator);
        this.delegate = nimbusJwtDecoder;
    }

    @Override
    public Jwt decode(String token) throws JwtException {
        return delegate.decode(token);
    }
}