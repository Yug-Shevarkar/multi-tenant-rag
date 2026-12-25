package com.yug.rag.datasource;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "data_sources")
public class SourceConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id")
    private UUID tenantId;
    private String name;
    private String type;

    @Column(columnDefinition = "text")
    private String config;

    protected SourceConfig() {
    }

    public SourceConfig(UUID tenantId, String name, String type, String config) {
        this.tenantId = tenantId;
        this.name = name;
        this.type = type;
        this.config = config;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public String getConfig() {
        return config;
    }
}