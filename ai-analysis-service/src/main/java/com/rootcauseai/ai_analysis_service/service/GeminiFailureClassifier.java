
package com.rootcauseai.ai_analysis_service.service;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.web.client.ResourceAccessException;

import com.google.genai.errors.ApiException;

/**
 * Classifies Gemini failures so permanent quota and request errors
 * are not retried unnecessarily.
 */
public class GeminiFailureClassifier {

    private static final Pattern RETRY_DELAY_SECONDS = Pattern.compile(
            "(?i)retryDelay\\s*\"?\\s*:\\s*\"?(\\d+(?:\\.\\d+)?)s");

    private static final Pattern HUMAN_RETRY_DELAY = Pattern.compile(
            "(?i)retry in (?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+(?:\\.\\d+)?)s)?");

    private static final Pattern RETRY_AFTER_SECONDS = Pattern.compile(
            "(?i)retry[- ]after\\s*[:=]?\\s*(\\d+)\\s*(?:seconds?|secs?|s)?");

    public Failure classify(Throwable failure) {

        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {

            if (cause instanceof ApiException apiException) {

                int code = apiException.code();

                String message = apiException.message() == null
                        ? ""
                        : apiException.message();

                String lower = message.toLowerCase(Locale.ROOT);

                // Daily quota exceeded
                if (code == 429 && isDailyQuota(lower)) {
                    return new Failure(
                            Category.DAILY_QUOTA,
                            false,
                            retryAfter(message),
                            message);
                }

                // Rate limit exceeded
                if (code == 429) {
                    return new Failure(
                            Category.RATE_LIMIT,
                            true,
                            retryAfter(message),
                            message);
                }

                // Server errors
                if (code == 503 || code >= 500) {
                    return new Failure(
                            Category.TRANSIENT,
                            true,
                            retryAfter(message),
                            message);
                }

                // Other client errors
                if (code >= 400 && code < 500) {
                    return new Failure(
                            Category.PERMANENT,
                            false,
                            null,
                            message);
                }
            }

            // Network and timeout errors
            if (cause instanceof IOException
                    || cause instanceof SocketTimeoutException
                    || cause instanceof ResourceAccessException) {

                return new Failure(
                        Category.TRANSIENT,
                        true,
                        null,
                        cause.getMessage());
            }
        }

        return new Failure(
                Category.PERMANENT,
                false,
                null,
                failure == null
                        ? "Unknown Gemini failure"
                        : failure.getMessage());
    }

    private boolean isDailyQuota(String message) {

        return message.contains("per day")
                || message.contains("daily")
                || message.contains("requests per day")
                || message.contains("daily quota");
    }

    /**
     * Extracts retry duration from Gemini or standard error messages.
     */
    private Duration retryAfter(String message) {

        if (message == null || message.isBlank()) {
            return null;
        }

        Matcher matcher;

        // 1. Gemini structured RetryInfo:
        // retryDelay: "11704s"
        matcher = RETRY_DELAY_SECONDS.matcher(message);

        if (matcher.find()) {
            try {
                double seconds = Double.parseDouble(matcher.group(1));

                return Duration.ofMillis(
                        (long) Math.ceil(seconds * 1000));

            } catch (NumberFormatException ignored) {
                // Try another format
            }
        }

        // 2. Human-readable format:
        // Please retry in 3h15m4.067s
        matcher = HUMAN_RETRY_DELAY.matcher(message);

        if (matcher.find()) {
            try {
                long hours = matcher.group(1) == null
                        ? 0
                        : Long.parseLong(matcher.group(1));

                long minutes = matcher.group(2) == null
                        ? 0
                        : Long.parseLong(matcher.group(2));

                double seconds = matcher.group(3) == null
                        ? 0
                        : Double.parseDouble(matcher.group(3));

                long totalMillis = hours * 3_600_000L
                        + minutes * 60_000L
                        + (long) Math.ceil(seconds * 1000);

                return Duration.ofMillis(totalMillis);

            } catch (NumberFormatException ignored) {
                // Try another format
            }
        }

        // 3. Standard Retry-After format:
        // Retry-After: 120
        matcher = RETRY_AFTER_SECONDS.matcher(message);

        if (matcher.find()) {
            try {
                return Duration.ofSeconds(
                        Long.parseLong(matcher.group(1)));

            } catch (NumberFormatException ignored) {
                return null;
            }
        }

        return null;
    }

    public enum Category {
        DAILY_QUOTA,
        RATE_LIMIT,
        TRANSIENT,
        PERMANENT
    }

    public record Failure(
            Category category,
            boolean retryable,
            Duration retryAfter,
            String reason) {
    }
}
