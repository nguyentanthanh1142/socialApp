package com.ntt.feed_service.controller;


import com.ntt.common_lib.dto.ApiResponse;
import com.ntt.feed_service.dto.response.FeedPageResponse;
import com.ntt.feed_service.dto.response.FeedResponse;
import com.ntt.feed_service.service.FeedService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class FeedController {

    FeedService feedService;

    @GetMapping("/my-feed")
    ApiResponse<FeedPageResponse<FeedResponse>> getMyFeed(
            @RequestParam(required = false) Double checkpoint,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "recent") String sort) {

        return ApiResponse.<FeedPageResponse<FeedResponse>>builder()
                .result(feedService.getMyFeeds(checkpoint, size, sort))
                .build();
    }

    @PostMapping("/read")
    ApiResponse<Void> readFeed(@RequestBody List<String> postIds)
    {
        feedService.markRead(postIds);
        return ApiResponse.<Void>builder()
                .build();
    }
    @PostMapping("/checkpoint")
    ApiResponse<Void> readFeed(@RequestParam("lastPostId")  String lastPostIds)
    {
        feedService.updateCheckpoint(lastPostIds);
        return ApiResponse.<Void>builder()
                .build();
    }
}

