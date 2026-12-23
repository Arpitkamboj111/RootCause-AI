package com.rootcauseai.telemetry_service.security;

import java.io.IOException;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.rootcauseai.rootcause_common.security.JwtUtil;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import com.rootcauseai.rootcause_common.security.TenantContext;
import java.util.UUID;

import com.rootcauseai.telemetry_service.repository.ProjectRepository;
import com.rootcauseai.telemetry_service.repository.UserRepository;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final CustomUserDetailsService userDetailsService;
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return "/v1/traces".equals(path)
                || "/api/v1/auth/login".equals(path)
                || "/api/v1/auth/register".equals(path)
                || "/api/v1/telemetry/health".equals(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        try {
            final String authHeader = request.getHeader("Authorization");

            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                filterChain.doFilter(request, response);
                return;
            }

            final String token = authHeader.substring(7);

            try {
                String username = jwtUtil.extractUsername(token);

                if (username != null &&
                        SecurityContextHolder.getContext().getAuthentication() == null) {

                    UserDetails userDetails = userDetailsService.loadUserByUsername(username);

                    if (!jwtUtil.isTokenValid(token, userDetails)) {
                        throw new IllegalArgumentException("Invalid JWT");
                    }

                    var claims = jwtUtil.getClaims(token);

                    var user = userRepository.findByUsername(username)
                            .orElseThrow(() -> new IllegalArgumentException("Invalid user"));

                    UUID tokenTenant = requiredUuidClaim(
                            claims.get("tenantId", String.class), "tenantId");
                    UUID tokenProject = requiredUuidClaim(
                            claims.get("projectId", String.class), "projectId");

                    if (!user.getTenant().getId().equals(tokenTenant)
                            || !"ACTIVE".equals(user.getTenant().getStatus())) {
                        throw new IllegalArgumentException("Invalid tenant");
                    }

                    projectRepository.findByIdAndTenant_Id(tokenProject, tokenTenant)
                            .filter(p -> "ACTIVE".equals(p.getStatus()))
                            .orElseThrow(() -> new IllegalArgumentException("Invalid project"));

                    TenantContext.set(tokenTenant, tokenProject);

                    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                            userDetails,
                            null,
                            userDetails.getAuthorities());

                    authentication.setDetails(
                            new WebAuthenticationDetailsSource()
                                    .buildDetails(request));

                    SecurityContextHolder.getContext()
                            .setAuthentication(authentication);
                }

            } catch (JwtException | IllegalArgumentException | UsernameNotFoundException ex) {

                SecurityContextHolder.clearContext();

                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.getWriter().write(
                        "{\"status\":401,\"message\":\"Invalid or expired JWT token\"}");
                return;
            }

            filterChain.doFilter(request, response);

        } finally {
            TenantContext.clear();
        }
    }

    private UUID requiredUuidClaim(String value, String claimName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing " + claimName + " claim");
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid " + claimName + " claim", ex);
        }
    }
}
