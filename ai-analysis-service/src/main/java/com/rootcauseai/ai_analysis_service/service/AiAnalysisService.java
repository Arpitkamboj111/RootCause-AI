
package com.rootcauseai.ai_analysis_service.service;

import java.util.List;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.ai.chat.client.ChatClient;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.rootcauseai.ai_analysis_service.dto.AnalysisResponse;
import com.rootcauseai.ai_analysis_service.entity.IncidentAnalysis;
import com.rootcauseai.ai_analysis_service.repository.AnalysisRepository;
import com.rootcauseai.rootcause_common.dto.AnalysisRequest;
import com.rootcauseai.rootcause_common.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;
import com.rootcauseai.rootcause_common.security.TenantContext;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class AiAnalysisService {

        private final AnalysisRepository analysisRepository;
        private final ChatClient chatClient;
        private final IncidentVectorService incidentVectorService;
        private final GeminiFailureClassifier failureClassifier = new GeminiFailureClassifier();

        @Value("${analysis.gemini.max-attempts:3}")
        private int maxGeminiAttempts = 3;
        @Value("${analysis.retry.daily-quota-delay:PT24H}")
        private Duration dailyQuotaRetryDelay = Duration.ofHours(24);
        @Value("${analysis.retry.transient-delay:PT2M}")
        private Duration transientRetryDelay = Duration.ofMinutes(2);
        @Value("${analysis.retry.max-scheduled-attempts:5}")
        private int maxScheduledRetries = 5;

        public AnalysisResponse saveIncident(AnalysisRequest request) {

                IncidentAnalysis incident = IncidentAnalysis.builder()
                                .tenantId(TenantContext.tenantId() != null ? TenantContext.tenantId()
                                                : request.getTenantId())
                                .projectId(TenantContext.projectId() != null ? TenantContext.projectId()
                                                : request.getProjectId())
                                .serviceName(request.getServiceName())
                                .errorMessage(request.getErrorMessage())
                                .errorType(request.getErrorType())
                                .exceptionMessage(request.getExceptionMessage())
                                .stackTrace(request.getStackTrace())
                                .severity(request.getSeverity())
                                .traceId(request.getTraceId())
                                .status("PENDING")
                                .build();

                IncidentAnalysis saved = analysisRepository.save(incident);
                saved.setStatus("IN_PROGRESS");
                saved = analysisRepository.save(saved);
                return analyzeSavedIncident(saved, request, 0);
        }

        public void retryClaimedIncident(Long id, UUID tenantId, UUID projectId) {
                IncidentAnalysis incident = analysisRepository
                                .findByIdAndTenantIdAndProjectId(id, tenantId, projectId)
                                .orElse(null);
                if (incident == null || !"IN_PROGRESS".equals(incident.getStatus())) {
                        return;
                }
                AnalysisRequest request = new AnalysisRequest(
                                incident.getServiceName(),
                                incident.getErrorMessage(),
                                incident.getErrorType(),
                                incident.getExceptionMessage(),
                                incident.getStackTrace(),
                                incident.getSeverity(),
                                incident.getTraceId(),
                                tenantId,
                                projectId);
                analyzeSavedIncident(incident, request, incident.getRetryCount());
        }

        private AnalysisResponse analyzeSavedIncident(
                        IncidentAnalysis saved, AnalysisRequest request, int scheduledRetryCount) {
                UUID tenantId = saved.getTenantId();
                UUID projectId = saved.getProjectId();
                long startedAt = System.currentTimeMillis();
                String similarIncidentContext = getSimilarIncidentContext(request, saved);
                String aiResult = null;
                GeminiFailureClassifier.Failure failure = null;

                for (int attempt = 1; attempt <= Math.max(1, maxGeminiAttempts); attempt++) {
                        log.info("Gemini analysis attempt {} for incident {} tenant {} project {} status {}",
                                        attempt, saved.getId(), tenantId, projectId, saved.getStatus());
                        try {
                                aiResult = chatClient.prompt()

                                                .system("""
                                                                You are an expert Production Incident Investigation Assistant
                                                                specializing in distributed systems, Java applications,
                                                                databases, microservices, and infrastructure troubleshooting.

                                                                Your responsibility is to investigate incidents using ONLY
                                                                the supplied incident data and historical context.

                                                                ANALYSIS RULES:

                                                                1. Carefully examine every supplied field, including service
                                                                   name, severity, error message, exception type, exception
                                                                   message, stack trace, trace ID, and historical context.

                                                                2. Never ignore information that is explicitly provided.

                                                                3. If a stack trace is provided, analyze its method names,
                                                                   class names, file names, and line numbers.
                                                                   Never claim that a stack trace is missing when one exists.

                                                                4. If exception details are provided, use them as evidence
                                                                   to explain the failure.

                                                                5. Distinguish between:
                                                                   - Confirmed observations supported by evidence.
                                                                   - Probable root causes based on available evidence.
                                                                   - Hypotheses that require additional investigation.

                                                                6. Do not invent database metrics, connection pool statistics,
                                                                   network failures, logs, or infrastructure conditions.

                                                                7. Historical incidents may support the investigation but
                                                                   must not be treated as proof of the current root cause.

                                                                8. If information is missing, explicitly identify which
                                                                   additional telemetry is required.

                                                                9. Suggested fixes must directly relate to the identified
                                                                   evidence and probable cause.

                                                                Return exactly these three sections:

                                                                ROOT_CAUSE:
                                                                Explain the probable root cause and reasoning.
                                                                Clearly distinguish confirmed facts from hypotheses.

                                                                EVIDENCE:
                                                                List the actual evidence from the current incident.
                                                                Include relevant stack trace and exception details.
                                                                Identify missing diagnostic information separately.

                                                                SUGGESTED_FIX:
                                                                Provide prioritized, actionable troubleshooting
                                                                and remediation steps.
                                                                """)

                                                .user("""
                                                                Analyze this production incident using the current incident data
                                                                and the historical context below.

                                                                CURRENT INCIDENT DETAILS:

                                                                Service: %s
                                                                Severity: %s
                                                                Trace ID: %s
                                                                Error: %s
                                                                Exception Type: %s
                                                                Exception Message: %s
                                                                Stack Trace: %s

                                                                SIMILAR HISTORICAL INCIDENTS:
                                                                %s

                                                                Analyze all supplied fields carefully.
                                                                Do not ignore any available exception or stack trace information.
                                                                Use historical incidents only as supporting evidence.
                                                                Clearly distinguish confirmed observations from probable causes.
                                                                """
                                                                .formatted(
                                                                                safe(request.getServiceName()),
                                                                                safe(request.getSeverity()),
                                                                                safe(request.getTraceId()),
                                                                                safe(request.getErrorMessage()),
                                                                                safe(request.getErrorType()),
                                                                                safe(request.getExceptionMessage()),
                                                                                safe(request.getStackTrace()),
                                                                                similarIncidentContext))

                                                .call().content();
                                failure = null;
                                break;
                        } catch (Exception ex) {
                                failure = failureClassifier.classify(ex);
                                log.warn("Gemini failure incident {} tenant {} project {} attempt {} category {} retryable {}: {}",
                                                saved.getId(), tenantId, projectId, attempt, failure.category(),
                                                failure.retryable(), failure.reason());
                                if (!failure.retryable() || attempt >= Math.max(1, maxGeminiAttempts)) {
                                        break;
                                }
                                Duration delay = failure.retryAfter() != null ? failure.retryAfter()
                                                : Duration.ofSeconds(Math.min(20, 2L << (attempt - 1)));
                                try {
                                        Thread.sleep(Math.max(0, delay.toMillis()));
                                } catch (InterruptedException interrupted) {
                                        Thread.currentThread().interrupt();
                                        failure = new GeminiFailureClassifier.Failure(
                                                        GeminiFailureClassifier.Category.TRANSIENT, true, null,
                                                        "Gemini retry interrupted");
                                        break;
                                }
                        }
                }

                if (failure != null) {
                        Duration retryDelay = switch (failure.category()) {
                                case DAILY_QUOTA -> failure.retryAfter() != null
                                                ? failure.retryAfter()
                                                : dailyQuotaRetryDelay;
                                case RATE_LIMIT, TRANSIENT -> transientRetryDelay;
                                case PERMANENT -> null;
                        };
                        Instant nextRetry = scheduledRetryCount >= maxScheduledRetries
                                        || retryDelay == null ? null : Instant.now().plus(retryDelay);
                        saved.setStatus("FAILED");
                        saved.setFailureCategory(failure.category().name());
                        saved.setFailureReason(truncate(failure.reason(), 2000));
                        saved.setNextRetryAt(nextRetry);
                        analysisRepository.save(saved);
                        log.warn("Analysis failed incident {} tenant {} project {} status FAILED category {} nextRetryAt {}",
                                        saved.getId(), tenantId, projectId, failure.category(), nextRetry);
                        String message = failure.category() == GeminiFailureClassifier.Category.PERMANENT
                                        ? "Incident saved; AI analysis failed because the request cannot be retried."
                                        : "Incident saved; AI analysis is temporarily unavailable."
                                                        + (nextRetry == null ? " Automatic retries are exhausted."
                                                                        : "");
                        return response(saved, message);
                }

                saved.setProbableRootCause(extractSection(aiResult, "ROOT_CAUSE:", "EVIDENCE:"));
                saved.setEvidence(extractSection(aiResult, "EVIDENCE:", "SUGGESTED_FIX:"));
                saved.setSuggestedFix(extractSection(aiResult, "SUGGESTED_FIX:", null));
                saved.setStatus("COMPLETED");
                saved.setFailureCategory(null);
                saved.setFailureReason(null);
                saved.setNextRetryAt(null);
                saved = analysisRepository.save(saved);
                try {
                        incidentVectorService.storeIncident(saved.getId(), saved.getServiceName(),
                                        saved.getErrorMessage(), saved.getStackTrace(), saved.getProbableRootCause(),
                                        saved.getEvidence(), saved.getSuggestedFix(), tenantId, projectId);
                } catch (Exception vectorException) {
                        log.error("Failed to store completed incident {} in vector store", saved.getId(),
                                        vectorException);
                }
                log.info("Analysis completed incident {} tenant {} project {} in {} ms",
                                saved.getId(), tenantId, projectId, System.currentTimeMillis() - startedAt);
                return response(saved, "Incident analysis completed successfully.");
        }

        public boolean claimAndRetry(AnalysisRepository.RetryCandidate candidate) {
                Instant now = Instant.now();
                int claimed = analysisRepository.claimRetry(candidate.getId(), candidate.getTenantId(),
                                candidate.getProjectId(), now, maxScheduledRetries);
                if (claimed != 1) {
                        return false;
                }
                retryClaimedIncident(candidate.getId(), candidate.getTenantId(), candidate.getProjectId());
                return true;
        }

        private AnalysisResponse response(IncidentAnalysis incident, String message) {
                return AnalysisResponse.builder().id(incident.getId()).serviceName(incident.getServiceName())
                                .status(incident.getStatus()).message(message)
                                .probableRootCause(incident.getProbableRootCause()).evidence(incident.getEvidence())
                                .suggestedFix(incident.getSuggestedFix()).build();
        }

        private String truncate(String text, int maxLength) {
                if (text == null)
                        return "Gemini analysis failed";
                return text.length() <= maxLength ? text : text.substring(0, maxLength);
        }

        private String safe(String value) {
                return value == null || value.isBlank() ? "Not provided" : value;
        }

        private String extractSection(
                        String response,
                        String startMarker,
                        String endMarker) {

                int start = response.indexOf(startMarker);

                if (start < 0) {
                        return "Section not returned by the AI model.";
                }

                start += startMarker.length();

                int end = endMarker == null
                                ? response.length()
                                : response.indexOf(endMarker, start);

                if (end < 0) {
                        end = response.length();
                }

                return response.substring(start, end).trim();
        }

        public AnalysisResponse getIncidentById(Long id) {
                IncidentAnalysis incident = analysisRepository
                                .findByIdAndTenantIdAndProjectId(id, TenantContext.tenantId(),
                                                TenantContext.projectId())
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Incident not found with ID: " + id));

                return AnalysisResponse.builder()
                                .id(incident.getId())
                                .serviceName(incident.getServiceName())
                                .status(incident.getStatus())
                                .message("Incident retrieved successfully")
                                .probableRootCause(incident.getProbableRootCause())
                                .evidence(incident.getEvidence())
                                .suggestedFix(incident.getSuggestedFix())
                                .build();
        }

        public Page<IncidentAnalysis> getIncidents(
                        int page,
                        int size,
                        String serviceName,
                        String severity,
                        String status) {

                if (page < 0) {
                        throw new IllegalArgumentException(
                                        "Page number cannot be negative");
                }

                if (size < 1 || size > 100) {
                        throw new IllegalArgumentException(
                                        "Page size must be between 1 and 100");
                }

                Specification<IncidentAnalysis> spec = (root, query, cb) -> cb.conjunction();
                spec = spec.and((root, query, cb) -> cb.and(cb.equal(root.get("tenantId"), TenantContext.tenantId()),
                                cb.equal(root.get("projectId"), TenantContext.projectId())));

                if (serviceName != null && !serviceName.isBlank()) {
                        spec = spec.and((root, query, cb) -> cb.equal(
                                        cb.lower(root.get("serviceName")),
                                        serviceName.trim().toLowerCase()));
                }

                if (severity != null && !severity.isBlank()) {
                        spec = spec.and((root, query, cb) -> cb.equal(
                                        cb.lower(root.get("severity")),
                                        severity.trim().toLowerCase()));
                }

                if (status != null && !status.isBlank()) {
                        spec = spec.and((root, query, cb) -> cb.equal(
                                        cb.lower(root.get("status")),
                                        status.trim().toLowerCase()));
                }

                Pageable pageable = PageRequest.of(
                                page,
                                size,
                                Sort.by(Sort.Direction.DESC, "id"));

                return analysisRepository.findAll(spec, pageable);
        }

        private String getSimilarIncidentContext(
                        AnalysisRequest request,
                        IncidentAnalysis saved) {

                try {

                        List<org.springframework.ai.document.Document> similarIncidents = incidentVectorService
                                        .findSimilarIncidents(
                                                        safe(request.getErrorMessage()) + "\n"
                                                                        + safe(request.getStackTrace()),
                                                        3, saved.getTenantId(), saved.getProjectId());

                        log.info(
                                        "Found {} similar historical incidents for incident ID: {}",
                                        similarIncidents.size(),
                                        saved.getId());

                        return similarIncidents.isEmpty()
                                        ? "No similar historical incidents found."
                                        : similarIncidents.stream()
                                                        .map(doc -> doc.getText())
                                                        .collect(java.util.stream.Collectors.joining(
                                                                        "\n\n---\n\n"));

                } catch (Exception ex) {

                        log.warn(
                                        "Similarity search failed for incident ID: {}. Continuing without historical context.",
                                        saved.getId(),
                                        ex);

                        return "No similar historical incidents found.";
                }
        }

}
