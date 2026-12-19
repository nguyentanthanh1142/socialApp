package com.ntt.common_web.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@AutoConfiguration
@EnableConfigurationProperties(JwtSecurityProperties.class)
public class JwtDecoderAutoConfiguration {

    @Bean(name = "rsaJwtDecoder")
    @ConditionalOnMissingBean(name = "rsaJwtDecoder")
    @ConditionalOnProperty(name = "spring.security.oauth2.resourceserver.jwt.jwk-set-uri")
    public JwtDecoder rsaJwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri,
            JwtSecurityProperties props) {

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        decoder.setJwtValidator(defaultValidator(props));
        return decoder;
    }

    @Bean(name = "serviceJwtDecoder")
    @ConditionalOnMissingBean(name = "serviceJwtDecoder")
    @ConditionalOnProperty(name = "app.security.service-token.secret")
    public JwtDecoder serviceJwtDecoder(JwtSecurityProperties props) {
        String secret = props.getServiceToken() != null
                ? props.getServiceToken().getSecret()
                : null;

        if (!StringUtils.hasText(secret)) {
            throw new IllegalStateException("app.security.service-token.secret must not be blank");
        }

        SecretKey key = new SecretKeySpec(
                secret.getBytes(StandardCharsets.UTF_8),
                "HmacSHA512");

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS512)
                .build();
        decoder.setJwtValidator(defaultValidator(props));
        return decoder;
    }

    private OAuth2TokenValidator<Jwt> defaultValidator(JwtSecurityProperties props) {
        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();

        if (StringUtils.hasText(props.getIssuer())) {
            validators.add(JwtValidators.createDefaultWithIssuer(props.getIssuer()));
        } else {
            validators.add(JwtValidators.createDefault());
        }

        Duration clockSkew = props.getClockSkew() != null
                ? props.getClockSkew()
                : Duration.ofSeconds(30);
        validators.add(new JwtTimestampValidator(clockSkew));

        return new DelegatingOAuth2TokenValidator<>(validators);
    }
}