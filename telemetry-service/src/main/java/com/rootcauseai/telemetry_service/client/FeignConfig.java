
package com.rootcauseai.telemetry_service.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import feign.RequestInterceptor;
import jakarta.servlet.http.HttpServletRequest;

@Configuration
public class FeignConfig {

    @Value("${internal.api-key}")
    private String internalApiKey;

    @Bean
    public RequestInterceptor requestInterceptor() {

        return requestTemplate -> {

            // Add internal API key for service-to-service communication
            requestTemplate.header(
                    "X-INTERNAL-API-KEY",
                    internalApiKey);

            // Forward user Authorization header if available
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder
                            .getRequestAttributes();

            if (attributes == null) {
                return;
            }

            HttpServletRequest request = attributes.getRequest();

            String authorization = request.getHeader("Authorization");

            if (authorization != null && !authorization.isBlank()) {
                requestTemplate.header("Authorization", authorization);
            }

            String cookie = request.getHeader("Cookie");

            if (cookie != null && !cookie.isBlank()) {
                requestTemplate.header("Cookie", cookie);
            }
        };
    }
}
