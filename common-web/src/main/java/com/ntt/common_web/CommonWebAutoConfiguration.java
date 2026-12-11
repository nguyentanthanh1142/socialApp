package com.ntt.common_web;

import com.ntt.common_web.exception.GlobalExceptionHandler;
import com.ntt.common_web.internal.ServiceTokenGenerator;
import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(RequestInterceptor.class)
public class CommonWebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    ServiceCallExceptionHandler commonServiceCallExceptionHandler() {
        return new ServiceCallExceptionHandler();
    }

    @Bean
    @ConditionalOnMissingBean(name = "commonServiceTokenGenerator")
    ServiceTokenGenerator commonServiceTokenGenerator(
            @Value("${spring.application.name:unknown-service}") String serviceName,
            @Value("${jwt.serviceKey:${jwt.signerKey}}") String key) {
        return new ServiceTokenGenerator(serviceName, key);
    }

    @Bean
    @ConditionalOnMissingBean(name = "commonTraceAndUserFilterRegistration")
    public FilterRegistrationBean<TraceAndUserFilter> commonTraceAndUserFilterRegistration() {
        FilterRegistrationBean<TraceAndUserFilter> registration =
                new FilterRegistrationBean<>(new TraceAndUserFilter());
        registration.setName("commonTraceAndUserFilter");
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }

    @Bean
    @ConditionalOnMissingBean
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }
}