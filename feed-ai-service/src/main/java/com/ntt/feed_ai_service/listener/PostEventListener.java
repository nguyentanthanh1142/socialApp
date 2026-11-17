package com.ntt.feed_ai_service.listener;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.feed_ai_service.model.PostEventMessage;
import com.ntt.feed_ai_service.service.PostTaggingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class PostEventListener {

    private static final Logger log = LoggerFactory.getLogger(PostEventListener.class);

    private final PostTaggingService taggingService;
    private final ObjectMapper objectMapper;

    public PostEventListener(PostTaggingService taggingService, ObjectMapper objectMapper) {
        this.taggingService = taggingService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "post-created", groupId = "feed-ai-service")
    public void onCreated(String payload) throws JsonProcessingException {
        handle(payload, false);
    }

    @KafkaListener(topics = "post-updated", groupId = "feed-ai-service")
    public void onUpdated(String payload) throws JsonProcessingException {
        handle(payload, false);
    }

    @KafkaListener(topics = "post-deleted", groupId = "feed-ai-service")
    public void onDeleted(String payload) throws JsonProcessingException {
        handle(payload, true);
    }

    private void handle(String payload, boolean delete) throws JsonProcessingException {
        log.debug("Received Kafka payload: {}", payload);
        PostEventMessage msg = objectMapper.readValue(payload, PostEventMessage.class);
        if (msg.postId() == null) {
            throw new IllegalArgumentException("Post event without postId");
        }
        log.info("Post event: postId={} delete={}", msg.postId(), delete);
        if (delete) {
            taggingService.deleteTags(msg.postId());
        } else {
            taggingService.tagPost(msg.postId(), msg.content(), msg.privacy());
        }
    }
}