package com.ntt.common_web.outbound;

import feign.Request;
import feign.codec.ErrorDecoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

import java.util.concurrent.TimeUnit;


public class OutboundFeignConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OutboundFeignConfiguration.class);

    @Value("${app.feign.outbound.connect-timeout-ms:3000}")
    private long connectTimeoutMs;

    @Value("${app.feign.outbound.read-timeout-ms:5000}")
    private long readTimeoutMs;

    @Bean
    public Request.Options outboundRequestOptions() {
        log.info("common-web: outbound Feign timeouts configured [connect={}ms, read={}ms]",
                connectTimeoutMs, readTimeoutMs);
        return new Request.Options(
                connectTimeoutMs, TimeUnit.MILLISECONDS,
                readTimeoutMs, TimeUnit.MILLISECONDS,
                true
        );
    }

    @Bean
    public ErrorDecoder outboundErrorDecoder() {
        log.info("common-web: outbound Feign error decoder ENABLED for a client");
        return new OutboundErrorDecoder();
    }
}
