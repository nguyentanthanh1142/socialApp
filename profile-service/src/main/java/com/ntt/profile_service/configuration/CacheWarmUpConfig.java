package com.ntt.profile_service.configuration;
import com.ntt.profile_service.service.UserProfileService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
public class CacheWarmUpConfig {

    @Bean
    CommandLineRunner runWarmUp(UserProfileService userProfileService) {
        return args -> {
            try {
                log.info("Starting automatic cache warm-up on application startup...");
                userProfileService.warmUpCacheForAllUsers();
                log.info("Cache warm-up completed successfully!");
            } catch (Exception e) {
                log.error("Failed to warm up cache on startup", e);
            }
        };
    }
}