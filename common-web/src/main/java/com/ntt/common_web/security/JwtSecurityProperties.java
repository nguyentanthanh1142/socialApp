package com.ntt.common_web.security;


import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.security")
public class JwtSecurityProperties {

    private String issuer = "ntt.com";
    private Duration clockSkew = Duration.ofSeconds(30);
    private ServiceToken serviceToken = new ServiceToken();

    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }

    public Duration getClockSkew() { return clockSkew; }
    public void setClockSkew(Duration clockSkew) { this.clockSkew = clockSkew; }

    public ServiceToken getServiceToken() { return serviceToken; }
    public void setServiceToken(ServiceToken serviceToken) { this.serviceToken = serviceToken; }

    public static class ServiceToken {
        private String secret;

        public String getSecret() { return secret; }
        public void setSecret(String secret) { this.secret = secret; }
    }
}
