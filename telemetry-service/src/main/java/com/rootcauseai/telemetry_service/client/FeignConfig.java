
package com.rootcauseai.telemetry_service.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import feign.RequestInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import com.rootcauseai.rootcause_common.security.TenantContext;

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
            if (TenantContext.tenantId() != null) requestTemplate.header("X-Tenant-Id", TenantContext.tenantId().toString());
            if (TenantContext.projectId() != null) requestTemplate.header("X-Project-Id", TenantContext.projectId().toString());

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
