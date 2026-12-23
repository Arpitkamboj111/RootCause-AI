package com.rootcauseai.ai_analysis_service.repository;

import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import com.rootcauseai.ai_analysis_service.entity.IncidentAnalysis;

@Repository
public interface AnalysisRepository extends JpaRepository<IncidentAnalysis, Long>, JpaSpecificationExecutor<IncidentAnalysis> {
    
    Optional<IncidentAnalysis> findByIdAndTenantIdAndProjectId(Long id,UUID tenantId,UUID projectId);

    @Query("""
            select a.id as id, a.tenantId as tenantId, a.projectId as projectId
            from IncidentAnalysis a
            where a.status = 'FAILED' and a.nextRetryAt <= :now and a.retryCount < :maxRetries
            order by a.nextRetryAt asc
            """)
    List<RetryCandidate> findRetryCandidates(
            @Param("now") Instant now, @Param("maxRetries") int maxRetries, Pageable pageable);

    @Modifying
    @Transactional
    @Query("""
            update IncidentAnalysis a
            set a.status = 'IN_PROGRESS', a.retryCount = a.retryCount + 1
            where a.id = :id and a.tenantId = :tenantId and a.projectId = :projectId
              and a.status = 'FAILED' and a.nextRetryAt <= :now and a.retryCount < :maxRetries
            """)
    int claimRetry(
            @Param("id") Long id,
            @Param("tenantId") UUID tenantId,
            @Param("projectId") UUID projectId,
            @Param("now") Instant now,
            @Param("maxRetries") int maxRetries);

    interface RetryCandidate {
        Long getId();
        UUID getTenantId();
        UUID getProjectId();
    }

}
