package com.ntt.identity_service;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Disabled("Kafka connection issues in test environment")
class IdentityServiceApplicationTests {

    @Test
    void contextLoads() {}
}
