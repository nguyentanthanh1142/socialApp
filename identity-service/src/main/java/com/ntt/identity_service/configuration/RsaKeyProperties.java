package com.ntt.identity_service.configuration;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "jwt")
public class RsaKeyProperties {
    private String keyId;
    private Resource privateKey;
    private Resource publicKey;
    private long validDuration;
    private long refreshDuration;
}