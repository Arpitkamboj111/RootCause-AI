package com.rootcauseai.telemetry_service.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.rootcauseai.rootcause_common.dto.TelemetryResponse;
import com.rootcauseai.rootcause_common.enums.EventType;
import com.rootcauseai.rootcause_common.enums.Severity;
import com.rootcauseai.rootcause_common.exception.ResourceNotFoundException;
import com.rootcauseai.telemetry_service.client.IncidentCorrelationClient;
import com.rootcauseai.telemetry_service.dto.TelemetryRequest;
import com.rootcauseai.telemetry_service.entity.Telemetry;
import com.rootcauseai.telemetry_service.repository.TelemetryRepository;
import com.rootcauseai.telemetry_service.repository.ProjectRepository;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import com.rootcauseai.rootcause_common.security.TenantContext;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TelemetryService {

        private final TelemetryRepository telemetryRepository;
        private final IncidentCorrelationClient incidentCorrelationClient;
        private final ProjectRepository projectRepository;

        @Transactional
        public TelemetryResponse events(TelemetryRequest req) {

                Telemetry savedTelemetry = telemetryRepository.save(toEntity(req));

                boolean isError = savedTelemetry.getEventType() == EventType.ERROR
                                || savedTelemetry.getSeverity() == Severity.ERROR
                                || savedTelemetry.getSeverity() == Severity.CRITICAL;

                if (isError) {

                        Long eventId = savedTelemetry.getId();

                        TransactionSynchronizationManager.registerSynchronization(
                                        new TransactionSynchronization() {

                                                @Override
                                                public void afterCommit() {

                                                        try {
                                                                incidentCorrelationClient
                                                                                .processTelemetryEvent(eventId);

                                                        } catch (Exception e) {
                                                                System.err.println(
                                                                                "Incident correlation failed for event ID: "
                                                                                                + eventId + ". Error: "
                                                                                                + e.getMessage());
                                                        }
                                                }
                                        });
                }

                return mapToResponse(savedTelemetry);
        }

        private TelemetryResponse mapToResponse(Telemetry savedTelemetry) {

                return TelemetryResponse.builder()
                                .id(savedTelemetry.getId())
                                .tenantId(savedTelemetry.getTenantId())
                                .projectId(savedTelemetry.getProjectId())
                                .serviceName(savedTelemetry.getServiceName())
                                .eventType(savedTelemetry.getEventType())
                                .severity(savedTelemetry.getSeverity())
                                .message(savedTelemetry.getMessage())
                                .eventTimestamp(savedTelemetry.getEventTimestamp())
                                .createdAt(savedTelemetry.getCreatedAt())
                                .traceId(savedTelemetry.getTraceId())
                                .environment(savedTelemetry.getEnvironment())
                                .errorType(savedTelemetry.getErrorType())
                                .exceptionMessage(savedTelemetry.getExceptionMessage())
                                .stackTrace(savedTelemetry.getStackTrace())
                                .build();
        }

        @Transactional
        public List<TelemetryResponse> ingestBatch(
                        List<TelemetryRequest> requests) {

                if (requests == null || requests.isEmpty()) {
                        throw new ResourceNotFoundException(
                                        "At least one telemetry event is required");
                }

                if (requests.size() > 500) {
                        throw new ResourceNotFoundException(
                                        "Maximum 500 events are allowed per batch");
                }

                List<Telemetry> entities = requests.stream()
                                .map(this::toEntity)
                                .toList();

                List<Telemetry> savedEvents = telemetryRepository.saveAll(entities);

                List<Long> errorEventIds = savedEvents.stream()
                                .filter(event -> event.getEventType() == EventType.ERROR
                                                || event.getSeverity() == Severity.ERROR
                                                || event.getSeverity() == Severity.CRITICAL)
                                .map(Telemetry::getId)
                                .toList();

                TransactionSynchronizationManager.registerSynchronization(
                                new TransactionSynchronization() {

                                        @Override
                                        public void afterCommit() {

                                                for (Long eventId : errorEventIds) {

                                                        try {
                                                                incidentCorrelationClient
                                                                                .processTelemetryEvent(eventId);

                                                        } catch (Exception e) {
                                                                System.err.println(
                                                                                "Incident correlation failed for event ID: "
                                                                                                + eventId + ". Error: "
                                                                                                + e.getMessage());
                                                        }
                                                }
                                        }
                                });

                return savedEvents.stream()
                                .map(this::mapToResponse)
                                .collect(Collectors.toList());
        }

        @Transactional
        public TelemetryResponse getById(Long id) {
                Telemetry telemetry = telemetryRepository.findByIdAndTenantIdAndProjectId(id, TenantContext.tenantId(), TenantContext.projectId())
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Telemetry event not found: " + id));

                return mapToResponse(telemetry);
        }

        @Transactional
        public Page<TelemetryResponse> searchEvents(
                        String serviceName,
                        EventType eventType,
                        Severity severity,
                        LocalDateTime fromTime,
                        LocalDateTime toTime,
                        int page,
                        int size) {

                if (page < 0 || size < 1 || size > 200) {
                        throw new ResourceNotFoundException(
                                        "Page must be >= 0 and size must be between 1 and 200");
                }

                if (fromTime != null && toTime != null
                                && fromTime.isAfter(toTime)) {
                        throw new ResourceNotFoundException(
                                        "fromTime cannot be after toTime");
                }

                Pageable pageable = PageRequest.of(
                                page,
                                size,
                                Sort.by(Sort.Direction.DESC, "eventTimestamp"));

                return telemetryRepository.searchEvents(
                                serviceName, eventType, severity,
                                fromTime, toTime, TenantContext.tenantId(), TenantContext.projectId(), pageable)
                                .map(this::mapToResponse);
        }

        @Transactional
        public List<TelemetryResponse> getByServiceName(String serviceName) {
                return telemetryRepository
                        .findByServiceNameAndTenantIdAndProjectIdOrderByEventTimestampDesc(serviceName, TenantContext.tenantId(), TenantContext.projectId())
                                .stream()
                                .map(this::mapToResponse)
                                .toList();
        }

        @Transactional
        public List<TelemetryResponse> getByTraceId(String traceId) {
                return telemetryRepository
                        .findByTraceIdAndTenantIdAndProjectIdOrderByEventTimestampDesc(traceId, TenantContext.tenantId(), TenantContext.projectId())
                                .stream()
                                .map(this::mapToResponse)
                                .toList();
        }

        private Telemetry toEntity(TelemetryRequest req) {
                UUID tenantId = TenantContext.tenantId();
                UUID projectId = TenantContext.projectId();
                if (tenantId == null || projectId == null) throw new org.springframework.security.access.AccessDeniedException("Project authentication required");
                if (projectRepository.findByIdAndTenant_Id(projectId, tenantId).filter(p -> "ACTIVE".equals(p.getStatus())).isEmpty())
                        throw new org.springframework.security.access.AccessDeniedException("Project is inactive or unavailable");
                return Telemetry.builder()
                                .tenantId(tenantId)
                                .projectId(projectId)
                                .serviceName(req.getServiceName())
                                .eventType(req.getEventType())
                                .severity(req.getSeverity())
                                .message(req.getMessage())
                                .eventTimestamp(req.getEventTimestamp())
                                .traceId(req.getTraceId())
                                .environment(req.getEnvironment())
                                .errorType(req.getErrorType())
                                .exceptionMessage(req.getExceptionMessage())
                                .stackTrace(req.getStackTrace())
                                .build();
        }

}
