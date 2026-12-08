package com.rootcauseai.telemetry_service.dto;

import java.util.UUID;

public record ProjectResponse(

        UUID id, 
        String name, 
        String description, 
        String status, 
        String apiKey) {
}
