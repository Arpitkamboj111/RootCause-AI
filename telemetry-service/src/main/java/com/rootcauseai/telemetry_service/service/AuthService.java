
package com.rootcauseai.telemetry_service.service;

import java.util.Map;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.rootcauseai.rootcause_common.exception.BusinessException;
import com.rootcauseai.rootcause_common.security.JwtUtil;
import com.rootcauseai.telemetry_service.dto.LoginRequest;
import com.rootcauseai.telemetry_service.dto.LoginResponse;
import com.rootcauseai.telemetry_service.dto.LoginResult;
import com.rootcauseai.telemetry_service.dto.RegisterRequest;
import com.rootcauseai.telemetry_service.dto.RegisterResponse;
import com.rootcauseai.telemetry_service.entity.User;
import com.rootcauseai.telemetry_service.enums.Role;
import com.rootcauseai.telemetry_service.repository.UserRepository;
import com.rootcauseai.telemetry_service.repository.TenantRepository;
import com.rootcauseai.telemetry_service.repository.ProjectRepository;
import com.rootcauseai.telemetry_service.entity.Tenant;
import com.rootcauseai.telemetry_service.entity.Project;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TenantRepository tenantRepository;
    private final ProjectRepository projectRepository;

    public LoginResult login(LoginRequest request) {

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.getUsername(),
                        request.getPassword()));

        User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
        if (!"ACTIVE".equals(user.getTenant().getStatus()))
            throw new BusinessException("Tenant is inactive");
        Project defaultProject = projectRepository
                .findByTenant_IdAndStatusOrderByCreatedAtAsc(user.getTenant().getId(), "ACTIVE").stream().findFirst()
                .orElseThrow(() -> new BusinessException("Tenant has no active project"));
        String token = jwtUtil.generateToken(authentication.getName(), Map.of(
                "tokenType", "access", "userId", user.getId(), "tenantId", user.getTenant().getId().toString(),
                "projectId", defaultProject.getId().toString(), "role", user.getRole().name()));

        LoginResponse response = new LoginResponse("Bearer", 86400);

        return new LoginResult(token, response);
    }

    @Transactional
    public RegisterResponse register(RegisterRequest request) {

        if (userRepository.existsByUsername(request.getUsername())) {
            throw new BusinessException("Username already exists");
        }

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BusinessException("Email already exists");
        }

        String baseSlug = request.getUsername().toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        String slug = baseSlug + "-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        Tenant tenant = tenantRepository
                .save(Tenant.builder().name(request.getUsername() + " Workspace").slug(slug).build());
        String rawKey = "rcp_" + Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes());

        String apiKeyPrefix = rawKey.substring(0, 12);
        Project project = projectRepository.save(
                Project.builder()
                        .tenant(tenant)
                        .name("Default Project")
                        .apiKeyPrefix(apiKeyPrefix)
                        .apiKeyHash(passwordEncoder.encode(rawKey))
                        .build());
        User user = User.builder()
                .username(request.getUsername())
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .role(Role.ADMIN)
                .enabled(true)
                .tenant(tenant)
                .build();

        User savedUser = userRepository.save(user);

        return new RegisterResponse(
                savedUser.getId(),
                savedUser.getUsername(),
                savedUser.getEmail(),
                savedUser.getRole().name(),
                savedUser.isEnabled(), tenant.getId(), project.getId(), rawKey);
    }

    private byte[] randomBytes() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return bytes;
    }
}
