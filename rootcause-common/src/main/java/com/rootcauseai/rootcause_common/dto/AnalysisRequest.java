
package com.rootcauseai.rootcause_common.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AnalysisRequest {

    @NotBlank
    private String serviceName;

    @NotBlank
    private String errorMessage;

    private String errorType;

    private String exceptionMessage;

    private String stackTrace;

    private String severity;

    private String traceId;

    private UUID tenantId;

    private UUID projectId;
}
