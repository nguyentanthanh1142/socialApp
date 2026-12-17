package com.ntt.identity_service;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
//@Disabled("Kafka connection issues in test environment")
@ActiveProfiles("test")
class IdentityServiceApplicationTests {

    @Test
    void contextLoads() {}
}
