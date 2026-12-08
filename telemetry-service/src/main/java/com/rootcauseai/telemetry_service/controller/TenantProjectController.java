package com.rootcauseai.telemetry_service.controller;

import java.security.SecureRandom;
import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import com.rootcauseai.rootcause_common.security.TenantContext;
import com.rootcauseai.rootcause_common.response.ApiResponse;
import com.rootcauseai.telemetry_service.entity.*;
import com.rootcauseai.telemetry_service.repository.*;
import com.rootcauseai.telemetry_service.dto.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class TenantProjectController {

  private final TenantRepository tenants;
  private final ProjectRepository projects;
  private final PasswordEncoder encoder;

  @GetMapping("/tenants/me")
  public ApiResponse<TenantResponse> me() {
    Tenant t = tenant();

    return ApiResponse.success("Tenant retrieved",
        new TenantResponse(
            t.getId(),
            t.getName(),
            t.getSlug(),
            t.getStatus(),
            t.getCreatedAt(),
            t.getUpdatedAt()));
  }

  @GetMapping("/tenants/me/projects")
  public ApiResponse<List<ProjectResponse>> myProjects() {
    return ApiResponse.success("Projects retrieved",
        projects.findByTenant_IdAndStatusOrderByCreatedAtAsc(tenant().getId(), "ACTIVE").stream()
            .map(p -> new ProjectResponse(p.getId(), p.getName(), p.getDescription(), p.getStatus(), null)).toList());
  }

  @PostMapping("/projects")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public ApiResponse<ProjectResponse> create(
      @Valid @RequestBody ProjectCreateRequest req) {

    String key = "rcp_" + Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(random());

    String prefix = key.substring(0, 12);

    Project p = projects.save(
        Project.builder()
            .tenant(tenant())
            .name(req.name())
            .description(req.description())
            .apiKeyPrefix(prefix)
            .apiKeyHash(encoder.encode(key))
            .build());

    return ApiResponse.success(
        "Project created; save the API key now",
        new ProjectResponse(
            p.getId(),
            p.getName(),
            p.getDescription(),
            p.getStatus(),
            key));
  }

  @GetMapping("/projects")
  public ApiResponse<List<ProjectResponse>> list() {
    return ApiResponse.success("Projects retrieved", myProjects().getData());
  }

  @GetMapping("/projects/id")
  public ApiResponse<ProjectResponse> get(@RequestParam UUID id) {
    Project p = owned(id);
    return ApiResponse.success("Project retrieved",
        new ProjectResponse(p.getId(), p.getName(), p.getDescription(), p.getStatus(), null));
  }

  @DeleteMapping("/projects/id")
  @Transactional
  public ApiResponse<Void> delete(@RequestParam UUID id) {
    Project p = owned(id);
    p.setStatus("REVOKED");
    return ApiResponse.success("Project API key revoked", null);
  }

  private Tenant tenant() {
    UUID id = TenantContext.tenantId();
    if (id == null)
      throw new AccessDeniedException("Authenticated tenant required");
    return tenants.findById(id).filter(t -> "ACTIVE".equals(t.getStatus()))
        .orElseThrow(() -> new AccessDeniedException("Tenant is inactive"));
  }

  private Project owned(UUID id) {
    return projects.findByIdAndTenant_Id(id, tenant().getId())
        .orElseThrow(() -> new AccessDeniedException("Project not found"));
  }

  private byte[] random() {
    byte[] b = new byte[32];
    new SecureRandom().nextBytes(b);
    return b;
  }
}
