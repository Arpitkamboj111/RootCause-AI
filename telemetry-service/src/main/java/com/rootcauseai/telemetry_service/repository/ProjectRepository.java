package com.rootcauseai.telemetry_service.repository;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.rootcauseai.telemetry_service.entity.Project;

@Repository 
public interface ProjectRepository extends JpaRepository<Project, UUID> {
    List<Project> findByTenant_IdAndStatusOrderByCreatedAtAsc(UUID tenantId, String status);

    Optional<Project> findByIdAndTenant_Id(UUID id, UUID tenantId);

    List<Project> findByStatus(String status);

    Optional<Project> findByApiKeyPrefixAndStatus(
            String apiKeyPrefix, String status);
}
