
package com.rootcauseai.telemetry_service.controller;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.rootcauseai.rootcause_common.enums.EventType;
import com.rootcauseai.rootcause_common.enums.Severity;
import com.rootcauseai.telemetry_service.dto.TelemetryRequest;
import com.rootcauseai.telemetry_service.service.TelemetryService;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;

@RestController
@RequiredArgsConstructor
public class OtlpTraceController {

    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private final TelemetryService telemetryService;

    @PostMapping(
            path = "/v1/traces",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> receiveTraces(@RequestBody JsonNode payload) {

        List<TelemetryRequest> requests = new ArrayList<>();

        JsonNode resourceSpans = payload.path("resourceSpans");

        for (JsonNode resourceSpan : resourceSpans) {

            JsonNode resource = resourceSpan.path("resource");
            JsonNode scopeSpans = resourceSpan.path("scopeSpans");

            String serviceName = getAttribute(
                    resource.path("attributes"), "service.name");

            String environment = getAttribute(
                    resource.path("attributes"),
                    "deployment.environment.name");

            if (environment == null) {
                environment = getAttribute(
                        resource.path("attributes"),
                        "deployment.environment");
            }

            for (JsonNode scopeSpan : scopeSpans) {

                for (JsonNode span : scopeSpan.path("spans")) {

                    JsonNode spanAttributes = span.path("attributes");

                    JsonNode exception = findException(span.path("events"));

                    String statusCode = span.path("status")
                            .path("code").asText();

                    String httpStatus = getAttribute(
                            spanAttributes, "http.response.status_code");

                    if (httpStatus == null) {
                        httpStatus = getAttribute(
                                spanAttributes, "http.status_code");
                    }

                    boolean error = isError(statusCode)
                            || exception != null
                            || isHttpError(httpStatus);

                    // Ignore successful spans.
                    if (!error) {
                        continue;
                    }

                    String errorType = exception != null
                            ? getAttribute(exception.path("attributes"),
                                    "exception.type")
                            : null;

                    String exceptionMessage = exception != null
                            ? getAttribute(exception.path("attributes"),
                                    "exception.message")
                            : null;

                    String stackTrace = exception != null
                            ? getAttribute(exception.path("attributes"),
                                    "exception.stacktrace")
                            : null;

                    String spanName = span.path("name").asText("unknown-span");

                    String message = "Error in span: " + spanName;

                    if (exceptionMessage != null) {
                        message += " | " + exceptionMessage;
                    }

                    if (httpStatus != null) {
                        message += " | HTTP Status: " + httpStatus;
                    }

                    TelemetryRequest request = new TelemetryRequest();

                    request.setServiceName(
                            serviceName != null ? serviceName : "unknown-service");

                    request.setEventType(EventType.ERROR);
                    request.setSeverity(Severity.ERROR);
                    request.setMessage(message);

                    request.setErrorType(errorType);
                    request.setExceptionMessage(exceptionMessage);
                    request.setStackTrace(stackTrace);

                    request.setCreatedAt(LocalDateTime.now(ZONE));

                    request.setEventTimestamp(convertTimestamp(
                            span.path("startTimeUnixNano").asText()));

                    request.setTraceId(span.path("traceId").asText());
                    request.setEnvironment(
                            environment != null ? environment : "unknown");

                    requests.add(request);
                }
            }
        }

        // Send only error events to Telemetry Service.
        for (int i = 0; i < requests.size(); i += 500) {

            List<TelemetryRequest> batch = requests.subList(
                    i, Math.min(i + 500, requests.size()));

            telemetryService.ingestBatch(batch);
        }

        return ResponseEntity.accepted().body(
                Map.of(
                        "message", "OTLP error events processed successfully",
                        "receivedErrors", requests.size()));
    }

    private JsonNode findException(JsonNode events) {

        for (JsonNode event : events) {

            if ("exception".equalsIgnoreCase(
                    event.path("name").asText())) {
                return event;
            }
        }

        return null;
    }

    private String getAttribute(JsonNode attributes, String key) {

        for (JsonNode attribute : attributes) {

            if (key.equals(attribute.path("key").asText())) {

                JsonNode value = attribute.path("value");

                if (value.has("stringValue")) {
                    return value.path("stringValue").asText();
                }

                if (value.has("intValue")) {
                    return value.path("intValue").asText();
                }

                if (value.has("boolValue")) {
                    return value.path("boolValue").asText();
                }
            }
        }

        return null;
    }

    private boolean isError(String statusCode) {
        return "2".equals(statusCode);
    }

    private boolean isHttpError(String statusCode) {

        try {
            return statusCode != null
                    && Integer.parseInt(statusCode) >= 400;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private LocalDateTime convertTimestamp(String timestamp) {

        try {
            long nanos = Long.parseLong(timestamp);

            long seconds = nanos / 1_000_000_000L;
            long remainingNanos = nanos % 1_000_000_000L;

            return Instant.ofEpochSecond(seconds, remainingNanos)
                    .atZone(ZONE)
                    .toLocalDateTime();

        } catch (Exception e) {
            return LocalDateTime.now(ZONE);
        }
    }
}
