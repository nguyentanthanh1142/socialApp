package com.ntt.post_service.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class DateTimeFormatterTest {

    private final DateTimeFormatter dateTimeFormatter = new DateTimeFormatter();

    @Test
    @DisplayName("Định dạng theo giây khi thời gian trôi qua dưới 60 giây")
    void format_lessThanOneMinute_returnsSeconds() {
        // Given
        Instant createdAt = Instant.now().minus(Duration.ofSeconds(25));

        // When
        String result = dateTimeFormatter.format(createdAt);

        // Then
        assertThat(result).endsWith("seconds");
    }

    @Test
    @DisplayName("Định dạng theo phút khi thời gian trôi qua từ 60 đến dưới 3600 giây")
    void format_betweenOneMinuteAndOneHour_returnsMinutes() {
        // Given
        Instant createdAt = Instant.now().minus(Duration.ofMinutes(5));

        // When
        String result = dateTimeFormatter.format(createdAt);

        // Then
        assertThat(result).endsWith("minutes");
        assertThat(result).isEqualTo("5minutes");
    }

    @Test
    @DisplayName("Định dạng theo giờ khi thời gian trôi qua từ 1 giờ đến dưới 24 giờ")
    void format_betweenOneHourAndOneDay_returnsHours() {
        // Given
        Instant createdAt = Instant.now().minus(Duration.ofHours(3));

        // When
        String result = dateTimeFormatter.format(createdAt);

        // Then
        assertThat(result).endsWith("hours");
        assertThat(result).isEqualTo("3hours");
    }

    @Test
    @DisplayName("Rơi vào nhánh Long.MAX_VALUE khi thời gian trôi qua từ 24 giờ trở lên")
    void format_moreThanOneDay_usesFallbackStrategy() {
        // Given
        Instant createdAt = Instant.now().minus(Duration.ofDays(2));

        // When
        String result = dateTimeFormatter.format(createdAt);

        // Then
        assertThat(result).endsWith("seconds");
    }
}