
package com.rootcauseai.ai_analysis_service.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.rootcauseai.rootcause_common.security.TenantContext;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class InternalApiKeyFilter extends OncePerRequestFilter {

    @Value("${internal.api-key}")
    private String internalApiKey;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("/api/v1/analysis".equals(request.getServletPath())
                && "POST".equalsIgnoreCase(request.getMethod()));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        try {
            String providedKey =
                    request.getHeader("X-INTERNAL-API-KEY");

            if (internalApiKey == null
                    || internalApiKey.isBlank()
                    || providedKey == null
                    || !MessageDigest.isEqual(
                            internalApiKey.getBytes(StandardCharsets.UTF_8),
                            providedKey.getBytes(StandardCharsets.UTF_8))) {

                response.sendError(
                        HttpServletResponse.SC_UNAUTHORIZED,
                        "Invalid internal API key");
                return;
            }

            String tenantHeader = request.getHeader("X-Tenant-Id");
            String projectHeader = request.getHeader("X-Project-Id");

            if (tenantHeader == null || projectHeader == null) {
                response.sendError(
                        HttpServletResponse.SC_UNAUTHORIZED,
                        "Missing tenant/project context");
                return;
            }

            UUID tenantId = UUID.fromString(tenantHeader);
            UUID projectId = UUID.fromString(projectHeader);

            TenantContext.set(tenantId, projectId);

            var authentication =
                    new UsernamePasswordAuthenticationToken(
                            "internal-service",
                            null,
                            AuthorityUtils.createAuthorityList("ROLE_INTERNAL"));

            SecurityContextHolder.getContext()
                    .setAuthentication(authentication);

            filterChain.doFilter(request, response);

        } catch (IllegalArgumentException ex) {

            response.sendError(
                    HttpServletResponse.SC_UNAUTHORIZED,
                    "Invalid tenant/project context");

        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }
}
