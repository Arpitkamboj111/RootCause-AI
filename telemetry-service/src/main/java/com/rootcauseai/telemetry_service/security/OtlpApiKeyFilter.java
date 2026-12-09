
package com.rootcauseai.telemetry_service.security;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.rootcauseai.rootcause_common.security.TenantContext;
import com.rootcauseai.telemetry_service.entity.Project;
import com.rootcauseai.telemetry_service.repository.ProjectRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class OtlpApiKeyFilter extends OncePerRequestFilter {

    private final ProjectRepository projectRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {

        String path = request.getServletPath();

        return !("/v1/traces".equals(path)
                || ("POST".equalsIgnoreCase(request.getMethod())
                    && ("/api/v1/telemetry/events".equals(path)
                    || "/api/v1/telemetry/events/batch".equals(path))));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        try {

            String apiKey = request.getHeader("X-OTLP-API-KEY");

            if (apiKey == null || !apiKey.startsWith("rcp_") || apiKey.length() <= 12) {
                unauthorized(response);
                return;
            }

            // Extract API key prefix
            String prefix = apiKey.substring(0, 12);

            // Find project using prefix
            Project project = projectRepository
                    .findByApiKeyPrefixAndStatus(prefix, "ACTIVE")
                    .filter(p -> passwordEncoder.matches(apiKey, p.getApiKeyHash()))
                    .orElse(null);

            if (project == null) {
                unauthorized(response);
                return;
            }

            // Validate tenant status
            if (!"ACTIVE".equals(project.getTenant().getStatus())) {
                unauthorized(response);
                return;
            }

            // Set tenant and project context
            TenantContext.set(
                    project.getTenant().getId(),
                    project.getId()
            );

            // Set Spring Security authentication
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            "project:" + project.getId(),
                            null,
                            AuthorityUtils.createAuthorityList("ROLE_PROJECT")
                    );

            SecurityContextHolder.getContext()
                    .setAuthentication(authentication);

            filterChain.doFilter(request, response);

        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private void unauthorized(HttpServletResponse response) throws IOException {

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        response.getWriter().write(
                "{\"status\":401,\"message\":\"Invalid OTLP API key\"}"
        );
    }
}
