package com.rootcauseai.ai_analysis_service.service;

import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.rootcauseai.ai_analysis_service.repository.AnalysisRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class AnalysisRetryScheduler {

    private final AnalysisRepository analysisRepository;
    private final AiAnalysisService aiAnalysisService;

    @Value("${analysis.retry.max-scheduled-attempts:5}")
    private int maxScheduledRetries;
    @Value("${analysis.retry.batch-size:20}")
    private int batchSize;

    @Scheduled(fixedDelayString = "${analysis.retry.poll-interval-ms:60000}")
    public void retryDueAnalyses() {
        var candidates = analysisRepository.findRetryCandidates(
                Instant.now(), maxScheduledRetries, PageRequest.of(0, Math.max(1, batchSize)));
        for (var candidate : candidates) {
            try {
                aiAnalysisService.claimAndRetry(candidate);
            } catch (Exception ex) {
                log.error("Scheduled analysis retry failed before completion for incident {} tenant {} project {}",
                        candidate.getId(), candidate.getTenantId(), candidate.getProjectId(), ex);
            }
        }
    }
}
