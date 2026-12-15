package com.ntt.chat_service.repository.htppclient;


import com.ntt.chat_service.dto.response.UserProfileResponse;
import com.ntt.common_lib.dto.ApiResponse;
import com.ntt.common_web.internal.InternalFeignConfiguration;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "profile-service", url = "${app.services.profile.url}", configuration = InternalFeignConfiguration.class)
public interface ProfileClient {
    @GetMapping("/internal/users/{userId}")
    ApiResponse<UserProfileResponse> getProfile(@PathVariable("userId") String userId);
}
