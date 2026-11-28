package com.ntt.identity_service.repository.httpClient;

import com.ntt.common_web.outbound.OutboundFeignConfiguration;
import com.ntt.identity_service.dto.response.OutboundUserResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "outbound-user-client", url = "https://www.googleapis.com",
        configuration = OutboundFeignConfiguration.class)
public interface OutboundUserClient {
    @GetMapping(value = "/oauth2/v1/userinfo")
    OutboundUserResponse exchangeToken(@RequestParam("alt") String alt,
                                       @RequestParam("access_token") String accessToken);
}
