package com.rootcauseai.telemetry_service.entity;

import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import jakarta.persistence.*;
import lombok.*;

@Entity 
@Table(name="tenants", indexes=@Index(name="idx_tenant_slug", columnList="slug", unique=true))
@Data 
@Builder 
@NoArgsConstructor 
@AllArgsConstructor
public class Tenant {

    @Id @GeneratedValue(strategy=GenerationType.UUID) 
    private UUID id;

    @Column(nullable=false, length=160) 
    private String name;

    @Column(nullable=false, unique=true, length=180) 
    private String slug;

    @Builder.Default 
    @Column(nullable=false, length=20) 
    private String status="ACTIVE";

    @CreationTimestamp 
    @Column(nullable=false, updatable=false) 
    private LocalDateTime createdAt;

    @UpdateTimestamp 
    private LocalDateTime updatedAt;
}
