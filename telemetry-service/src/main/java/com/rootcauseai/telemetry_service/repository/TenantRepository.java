package com.rootcauseai.telemetry_service.repository;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.rootcauseai.telemetry_service.entity.Tenant;

@Repository 
public interface TenantRepository extends JpaRepository<Tenant, UUID> { boolean existsBySlug(String slug); }
