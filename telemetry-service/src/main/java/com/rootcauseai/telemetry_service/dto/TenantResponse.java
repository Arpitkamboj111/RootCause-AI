package com.rootcauseai.telemetry_service.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data 
@AllArgsConstructor 
@NoArgsConstructor 
public class TenantResponse {


    private UUID id;

    private String name;
    
    private String slug;

    private String status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

}
