package com.yug.rag.datasource;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SourceConfigRepository extends JpaRepository<SourceConfig, UUID> {

    List<SourceConfig> findByTenantId(UUID tenantId);

    Optional<SourceConfig> findByIdAndTenantId(UUID id, UUID tenantId);
}