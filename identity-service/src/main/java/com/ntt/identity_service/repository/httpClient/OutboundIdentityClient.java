package com.ntt.identity_service.repository.httpClient;


import com.ntt.common_web.outbound.OutboundFeignConfiguration;
import com.ntt.identity_service.dto.request.ExchangeTokenRequest;
import com.ntt.identity_service.dto.response.ExchangeTokenResponse;
import feign.QueryMap;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;

@FeignClient(name="outbound-identity-client", url="https://oauth2.googleapis.com",
        configuration = OutboundFeignConfiguration.class)
public interface OutboundIdentityClient {
    @PostMapping(value = "/token", produces = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    ExchangeTokenResponse exchangeToken(@QueryMap ExchangeTokenRequest request);
}
