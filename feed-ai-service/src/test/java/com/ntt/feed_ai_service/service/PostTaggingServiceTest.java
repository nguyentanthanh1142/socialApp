package com.ntt.feed_ai_service.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PostTaggingServiceTest {

    @Test
    void parsesPlainJson() {
        var r = PostTaggingService.parse("{\"topics\":[\"tech\",\"gaming\"],\"toxic\":false}");
        assertEquals(List.of("tech", "gaming"), r.topics());
        assertFalse(r.toxic());
    }

    @Test
    void parsesJsonInsideMarkdownFence() {
        var r = PostTaggingService.parse("```json\n{\"topics\":[\"food\"],\"toxic\":true}\n```");
        assertEquals(List.of("food"), r.topics());
        assertTrue(r.toxic());
    }

    @Test
    void dropsTopicsOutsideAllowedList() {
        var r = PostTaggingService.parse("{\"topics\":[\"crypto\",\"Travel\"],\"toxic\":false}");
        assertEquals(List.of("travel"), r.topics());
    }

    @Test
    void keepsAtMostThreeTopics() {
        var r = PostTaggingService.parse("{\"topics\":[\"tech\",\"food\",\"music\",\"sport\"]}");
        assertEquals(3, r.topics().size());
    }

    @Test
    void fallsBackToOtherOnGarbage() {
        assertEquals(List.of("other"), PostTaggingService.parse("sorry I cannot").topics());
        assertEquals(List.of("other"), PostTaggingService.parse(null).topics());
        assertEquals(List.of("other"), PostTaggingService.parse("{not json}").topics());
    }

    @Test
    void emptyTopicsBecomeOther() {
        assertEquals(List.of("other"), PostTaggingService.parse("{\"topics\":[],\"toxic\":false}").topics());
    }
}
