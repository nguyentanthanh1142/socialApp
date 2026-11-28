package com.ntt.feed_ai_service.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AiRetryTask(
        @JsonProperty("postId") String postId,
        @JsonProperty("content") String content,
        @JsonProperty("privacy") String privacy,
        @JsonProperty("laneKey") String laneKey,
        @JsonProperty("retryCount") int retryCount
) {}
