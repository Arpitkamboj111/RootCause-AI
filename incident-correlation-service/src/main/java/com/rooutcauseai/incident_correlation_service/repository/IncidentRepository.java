package com.rooutcauseai.incident_correlation_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.rooutcauseai.incident_correlation_service.enitity.Incident;

@Repository 
public interface IncidentRepository extends JpaRepository<Incident , Long> {
     java.util.Optional<Incident> findByIdAndTenantIdAndProjectId(Long id, java.util.UUID tenantId, java.util.UUID projectId);
     org.springframework.data.domain.Page<Incident> findByTenantIdAndProjectId(java.util.UUID tenantId, java.util.UUID projectId, org.springframework.data.domain.Pageable pageable);

     boolean existsByIncidentKeyAndTenantIdAndProjectId(String incidentKey, java.util.UUID tenantId, java.util.UUID projectId);

}
