package com.ntt.feed_ai_service.configuration;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.codec.JsonJacksonCodec;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Configuration
public class RedissonConfig {

    @Value("${spring.data.redis.host:localhost}")
    private String redisHost;

    @Value("${spring.data.redis.port:6379}")
    private int redisPort;

    @Value("${spring.data.redis.username:default}")
    private String redisUsername;

    @Value("${spring.data.redis.password:}")
    private String redisPassword;

    @Value("${spring.data.redis.ssl.enabled:false}")
    private boolean ssl;

    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient() {
        Config config = new Config();
        config.setCodec(new JsonJacksonCodec());

        String scheme = ssl ? "rediss" : "redis";
        SingleServerConfig single = config.useSingleServer()
                .setAddress(String.format("%s://%s:%d", scheme, redisHost, redisPort));

        if (StringUtils.hasText(redisPassword)) {
            if (StringUtils.hasText(redisUsername)) {
                single.setUsername(redisUsername);
            }
            single.setPassword(redisPassword);
        }

        return Redisson.create(config);
    }
}