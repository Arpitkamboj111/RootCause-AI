package com.rootcauseai.ai_analysis_service.service;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.web.client.ResourceAccessException;

import com.google.genai.errors.ApiException;

/** Classifies Gemini failures so permanent quota and request errors are not retried. */
public class GeminiFailureClassifier {

    private static final Pattern RETRY_AFTER_SECONDS = Pattern.compile(
            "(?i)retry[- ]after\\s*[:=]?\\s*(\\d+)\\s*(?:seconds?|secs?|s)?");

    public Failure classify(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ApiException apiException) {
                int code = apiException.code();
                String message = apiException.message() == null ? "" : apiException.message();
                String lower = message.toLowerCase(Locale.ROOT);
                if (code == 429 && isDailyQuota(lower)) {
                    return new Failure(Category.DAILY_QUOTA, false, null, message);
                }
                if (code == 429) {
                    return new Failure(Category.RATE_LIMIT, true, retryAfter(message), message);
                }
                if (code == 503 || code >= 500) {
                    return new Failure(Category.TRANSIENT, true, retryAfter(message), message);
                }
                if (code >= 400 && code < 500) {
                    return new Failure(Category.PERMANENT, false, null, message);
                }
            }
            if (cause instanceof IOException
                    || cause instanceof SocketTimeoutException
                    || cause instanceof ResourceAccessException) {
                return new Failure(Category.TRANSIENT, true, null, cause.getMessage());
            }
        }
        return new Failure(Category.PERMANENT, false, null,
                failure == null ? "Unknown Gemini failure" : failure.getMessage());
    }

    private boolean isDailyQuota(String message) {
        return message.contains("per day") || message.contains("daily")
                || message.contains("requests per day")
                || message.contains("daily quota");
    }

    private Duration retryAfter(String message) {
        Matcher matcher = RETRY_AFTER_SECONDS.matcher(message);
        if (!matcher.find()) {
            return null;
        }
        try {
            return Duration.ofSeconds(Long.parseLong(matcher.group(1)));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public enum Category { DAILY_QUOTA, RATE_LIMIT, TRANSIENT, PERMANENT }

    public record Failure(Category category, boolean retryable, Duration retryAfter, String reason) { }
}
