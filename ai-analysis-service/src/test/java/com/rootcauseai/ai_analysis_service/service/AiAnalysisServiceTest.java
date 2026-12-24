package com.rootcauseai.ai_analysis_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import com.google.genai.errors.ClientException;
import com.google.genai.errors.ServerException;
import com.rootcauseai.ai_analysis_service.dto.AnalysisResponse;
import com.rootcauseai.ai_analysis_service.entity.IncidentAnalysis;
import com.rootcauseai.ai_analysis_service.repository.AnalysisRepository;
import com.rootcauseai.rootcause_common.dto.AnalysisRequest;

class AiAnalysisServiceTest {

    private AnalysisRepository repository;
    private ChatClient chatClient;
    private ChatClient.ChatClientRequestSpec prompt;
    private ChatClient.CallResponseSpec call;
    private IncidentVectorService vectorService;
    private AiAnalysisService service;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID projectId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        repository = mock(AnalysisRepository.class);
        chatClient = mock(ChatClient.class);
        prompt = mock(ChatClient.ChatClientRequestSpec.class);
        call = mock(ChatClient.CallResponseSpec.class);
        vectorService = mock(IncidentVectorService.class);
        service = new AiAnalysisService(repository, chatClient, vectorService);

        when(chatClient.prompt()).thenReturn(prompt);
        when(prompt.system(anyString())).thenReturn(prompt);
        when(prompt.user(anyString())).thenReturn(prompt);
        when(prompt.call()).thenReturn(call);
        when(vectorService.findSimilarIncidents(anyString(), anyInt(), any(), any()))
                .thenReturn(List.of());
        when(repository.save(any(IncidentAnalysis.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void dailyQuotaPersistsFailureWithoutRepeatingGeminiCall() {
        when(call.content()).thenThrow(new ClientException(
                429, "RESOURCE_EXHAUSTED", "Generate content requests per day limit exceeded"));

        AnalysisResponse response = service.saveIncident(request());

        assertEquals("FAILED", response.getStatus());
        assertEquals("Incident saved; AI analysis is temporarily unavailable.", response.getMessage());
        verify(prompt, times(1)).call();
        var saved = org.mockito.ArgumentCaptor.forClass(IncidentAnalysis.class);
        verify(repository, times(3)).save(saved.capture());
        IncidentAnalysis failed = saved.getAllValues().get(2);
        assertEquals("DAILY_QUOTA", failed.getFailureCategory());
        assertNotNull(failed.getNextRetryAt());
        assertEquals("FAILED", failed.getStatus());
    }

    @Test
    void transientFailureCanSucceedOnRetry() {
        when(call.content()).thenThrow(new ServerException(503, "UNAVAILABLE", "Retry-After: 0 seconds"))
                .thenReturn("ROOT_CAUSE: cause\nEVIDENCE: evidence\nSUGGESTED_FIX: fix");

        AnalysisResponse response = service.saveIncident(request());

        assertEquals("COMPLETED", response.getStatus());
        verify(prompt, times(2)).call();
        verify(repository).save(org.mockito.ArgumentMatchers.argThat(
                saved -> "COMPLETED".equals(saved.getStatus()) && saved.getNextRetryAt() == null));
    }

    @Test
    void maxGeminiAttemptsIsBoundedAndPermanent400IsNotRetried() {
        when(call.content()).thenThrow(new ServerException(503, "UNAVAILABLE", "Retry-After: 0 seconds"));
        AnalysisResponse exhausted = service.saveIncident(request());
        assertEquals("FAILED", exhausted.getStatus());
        verify(prompt, times(3)).call();

        when(call.content()).thenThrow(new ClientException(400, "INVALID_ARGUMENT", "bad request"));
        service.saveIncident(request());
        verify(prompt, times(4)).call();
    }

    @Test
    void concurrentScheduledClaimDoesNotCallGeminiAndIsTenantScoped() {
        AnalysisRepository.RetryCandidate candidate = mock(AnalysisRepository.RetryCandidate.class);
        when(candidate.getId()).thenReturn(39L);
        when(candidate.getTenantId()).thenReturn(tenantId);
        when(candidate.getProjectId()).thenReturn(projectId);
        when(repository.claimRetry(org.mockito.ArgumentMatchers.eq(39L),
                org.mockito.ArgumentMatchers.eq(tenantId), org.mockito.ArgumentMatchers.eq(projectId),
                any(Instant.class), org.mockito.ArgumentMatchers.eq(5))).thenReturn(0);

        boolean claimed = service.claimAndRetry(candidate);

        assertEquals(false, claimed);
        verify(repository).claimRetry(org.mockito.ArgumentMatchers.eq(39L),
                org.mockito.ArgumentMatchers.eq(tenantId), org.mockito.ArgumentMatchers.eq(projectId),
                any(Instant.class), org.mockito.ArgumentMatchers.eq(5));
        verify(chatClient, never()).prompt();
    }

    private AnalysisRequest request() {
        AnalysisRequest request = new AnalysisRequest();
        request.setServiceName("service");
        request.setErrorMessage("error");
        request.setSeverity("HIGH");
        request.setTenantId(tenantId);
        request.setProjectId(projectId);
        return request;
    }
}
