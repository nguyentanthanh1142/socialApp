package com.ntt.feed_ai_service.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PostEventMessage(String postId, String userId, String content, String privacy) {
}
