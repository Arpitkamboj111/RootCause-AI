package com.rootcauseai.telemetry_service.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.util.Streamable;
import org.springframework.stereotype.Repository;

import com.rootcauseai.rootcause_common.enums.EventType;
import com.rootcauseai.rootcause_common.enums.Severity;
import com.rootcauseai.telemetry_service.entity.Telemetry;

@Repository
public interface TelemetryRepository extends JpaRepository<Telemetry, Long> {

        Optional<Telemetry> findByIdAndTenantIdAndProjectId(Long id, java.util.UUID tenantId, java.util.UUID projectId);
        List<Telemetry> findByServiceNameAndTenantIdAndProjectIdOrderByEventTimestampDesc(String serviceName, java.util.UUID tenantId, java.util.UUID projectId);
        List<Telemetry> findByTraceIdAndTenantIdAndProjectIdOrderByEventTimestampDesc(String traceId, java.util.UUID tenantId, java.util.UUID projectId);

        List<Telemetry> findByServiceNameOrderByEventTimestampDesc(
                        String serviceName);

        List<Telemetry> findByTraceIdOrderByEventTimestampDesc(
                        String traceId);

        @Query("""
                        SELECT t FROM Telemetry t
                        WHERE
                            t.tenantId = :tenantId AND t.projectId = :projectId
                        AND
                            (CAST(:serviceName AS string) IS NULL
                                OR t.serviceName = :serviceName)
                        AND
                            (CAST(:eventType AS string) IS NULL
                                OR t.eventType = :eventType)
                        AND
                            (CAST(:severity AS string) IS NULL
                                OR t.severity = :severity)
                        AND
                            (CAST(:fromTime AS timestamp) IS NULL
                                OR t.eventTimestamp >= :fromTime)
                        AND
                            (CAST(:toTime AS timestamp) IS NULL
                                OR t.eventTimestamp <= :toTime)
                        """)
        Page<Telemetry> searchEvents(
                        @Param("serviceName") String serviceName,
                        @Param("eventType") EventType eventType,
                        @Param("severity") Severity severity,
                        @Param("fromTime") LocalDateTime fromTime,
                        @Param("toTime") LocalDateTime toTime,
                        @Param("tenantId") java.util.UUID tenantId,
                        @Param("projectId") java.util.UUID projectId,
                        Pageable pageable);

}
