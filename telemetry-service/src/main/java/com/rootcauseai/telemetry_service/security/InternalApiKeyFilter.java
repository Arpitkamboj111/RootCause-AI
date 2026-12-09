
package com.rootcauseai.telemetry_service.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

import com.rootcauseai.rootcause_common.security.TenantContext;
import com.rootcauseai.telemetry_service.entity.Project;
import com.rootcauseai.telemetry_service.repository.ProjectRepository;
import com.rootcauseai.telemetry_service.repository.TenantRepository;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class InternalApiKeyFilter extends OncePerRequestFilter {

        private final ProjectRepository projectRepository;
        private final TenantRepository tenantRepository;

        @Value("${internal.api-key}")
        private String configuredApiKey;

        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {

                String path = request.getServletPath();

                return !("GET".equalsIgnoreCase(request.getMethod())
                                && ("/api/v1/telemetry/events/id".equals(path)
                                                || "/api/v1/telemetry/traceId".equals(path)));
        }

        @Override
        protected void doFilterInternal(
                        HttpServletRequest request,
                        HttpServletResponse response,
                        FilterChain filterChain)
                        throws ServletException, IOException {

                try {
                        String providedApiKey = request.getHeader("X-INTERNAL-API-KEY");

                        if (configuredApiKey == null
                                        || configuredApiKey.isBlank()
                                        || providedApiKey == null
                                        || !MessageDigest.isEqual(
                                                        configuredApiKey.getBytes(StandardCharsets.UTF_8),
                                                        providedApiKey.getBytes(StandardCharsets.UTF_8))) {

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

                        // Validate tenant
                        var tenant = tenantRepository.findById(tenantId)
                                        .filter(t -> "ACTIVE".equals(t.getStatus()))
                                        .orElse(null);

                        if (tenant == null) {
                                response.sendError(
                                                HttpServletResponse.SC_UNAUTHORIZED,
                                                "Invalid or inactive tenant");
                                return;
                        }

                        // Validate project belongs to the tenant and is active
                        Project project = projectRepository
                                        .findByIdAndTenant_Id(projectId, tenantId)
                                        .filter(p -> "ACTIVE".equals(p.getStatus()))
                                        .orElse(null);

                        if (project == null) {
                                response.sendError(
                                                HttpServletResponse.SC_UNAUTHORIZED,
                                                "Invalid or inactive project");
                                return;
                        }

                        TenantContext.set(tenantId, projectId);

                        var authentication = new UsernamePasswordAuthenticationToken(
                                        "incident-correlation-service",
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
