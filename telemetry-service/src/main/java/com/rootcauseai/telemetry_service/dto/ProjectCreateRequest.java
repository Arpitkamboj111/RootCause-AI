package com.rootcauseai.telemetry_service.dto;

import jakarta.validation.constraints.NotBlank;

public record ProjectCreateRequest(@NotBlank String name, String description) {
}
