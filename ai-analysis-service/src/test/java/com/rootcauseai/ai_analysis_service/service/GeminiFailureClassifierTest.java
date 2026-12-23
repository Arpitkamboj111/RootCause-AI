package com.rootcauseai.ai_analysis_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.google.genai.errors.ClientException;
import com.google.genai.errors.ServerException;

class GeminiFailureClassifierTest {

    private final GeminiFailureClassifier classifier = new GeminiFailureClassifier();

    @Test
    void dailyQuota429IsNotRetried() {
        var failure = classifier.classify(new ClientException(
                429, "RESOURCE_EXHAUSTED", "Generate content requests per day limit exceeded"));

        assertEquals(GeminiFailureClassifier.Category.DAILY_QUOTA, failure.category());
        assertFalse(failure.retryable());
    }

    @Test
    void transient429UsesRetryAfterWhenProvided() {
        var failure = classifier.classify(new ClientException(
                429, "RESOURCE_EXHAUSTED", "Too many requests. Retry-After: 7 seconds"));

        assertEquals(GeminiFailureClassifier.Category.RATE_LIMIT, failure.category());
        assertTrue(failure.retryable());
        assertEquals(Duration.ofSeconds(7), failure.retryAfter());
    }

    @Test
    void serviceUnavailableIsTransientAndBadRequestIsPermanent() {
        var unavailable = classifier.classify(new ServerException(
                503, "UNAVAILABLE", "temporary"));
        var badRequest = classifier.classify(new ClientException(
                400, "INVALID_ARGUMENT", "invalid request"));

        assertEquals(GeminiFailureClassifier.Category.TRANSIENT, unavailable.category());
        assertTrue(unavailable.retryable());
        assertEquals(GeminiFailureClassifier.Category.PERMANENT, badRequest.category());
        assertFalse(badRequest.retryable());
    }
}
