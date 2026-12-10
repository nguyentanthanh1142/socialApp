package com.ntt.notification_service.repository.httpclient;

import com.ntt.common_web.internal.InternalFeignConfiguration;
import com.ntt.common_web.outbound.OutboundFeignConfiguration;
import com.ntt.notification_service.dto.EmailRequest;
import com.ntt.notification_service.dto.response.EmailResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "email-client", url = "${spring.notification.email.url}", configuration = OutboundFeignConfiguration.class)
public interface EmailClient {

    @PostMapping(value = "/v3/smtp/email", produces = MediaType.APPLICATION_JSON_VALUE)
    EmailResponse sendEmail(@RequestHeader("api-key") String apiKey, @RequestBody EmailRequest request) ;
}
