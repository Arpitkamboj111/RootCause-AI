
package com.rootcauseai.ai_analysis_service.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Index;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "incident_analysis", indexes = {
        @Index(name = "idx_analysis_tenant_project", columnList = "tenant_id, project_id"),
        @Index(name = "idx_analysis_trace", columnList = "trace_id")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IncidentAnalysis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(nullable = false)
    private String serviceName;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "error_type")
    private String errorType;

    @Column(name = "exception_message", columnDefinition = "TEXT")
    private String exceptionMessage;

    @Column(columnDefinition = "TEXT")
    private String stackTrace;

    private String severity;

    private String traceId;

    @Column(columnDefinition = "TEXT")
    private String probableRootCause;

    @Column(columnDefinition = "TEXT")
    private String evidence;

    @Column(columnDefinition = "TEXT")
    private String suggestedFix;

    @Column(nullable = false)
    private String status;

    @Column(name = "failure_category", length = 40)
    private String failureCategory;

    @Column(name = "failure_reason", columnDefinition = "TEXT")
    private String failureReason;

    @Column(name = "next_retry_at")
    private Instant nextRetryAt;

    @Builder.Default
    @Column(name = "retry_count", nullable = false, columnDefinition = "integer default 0")
    private int retryCount = 0;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();

        if (status == null) {
            status = "PENDING";
        }
    }
}
