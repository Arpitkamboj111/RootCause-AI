package com.rooutcauseai.incident_correlation_service.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.rooutcauseai.incident_correlation_service.enitity.Incident;

@Repository
public interface IncidentRepository extends JpaRepository<Incident, Long> {
     
     Optional<Incident> findByIdAndTenantIdAndProjectId(Long id, UUID tenantId,  UUID projectId);

     Page<Incident> findByTenantIdAndProjectId(UUID tenantId,UUID projectId, Pageable pageable);

     boolean existsByIncidentKeyAndTenantIdAndProjectId(String incidentKey, UUID tenantId,UUID projectId);

}
