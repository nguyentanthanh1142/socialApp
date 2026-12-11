package com.ntt.identity_service.configuration;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic notificationDelivery(
            @Value("${app.kafka.topics.notification-delivery.partitions:3}") int partitions,
            @Value("${app.kafka.topics.notification-delivery.replicas:1}") int replicas
    ) {
        return TopicBuilder.name("notification-delivery")
                .partitions(partitions)
                .replicas(replicas)
                .build();
    }
}