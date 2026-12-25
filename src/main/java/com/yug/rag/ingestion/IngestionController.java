package com.yug.rag.ingestion;

import com.yug.rag.connector.Connector;
import com.yug.rag.datasource.DataSourceService;
import com.yug.rag.datasource.SourceConfig;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class IngestionController {

    private final DataSourceService sources;
    private final IngestionStore store;
    private final IngestionWorker worker;

    public IngestionController(DataSourceService sources, IngestionStore store, IngestionWorker worker) {
        this.sources = sources;
        this.store = store;
        this.worker = worker;
    }

    @PostMapping("/data-sources/{id}/ingest")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, UUID> ingest(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID tenantId = UUID.fromString(jwt.getClaimAsString("tenant_id"));
        SourceConfig source = sources.find(tenantId, id);
        Connector connector = sources.connector(tenantId, id);
        UUID jobId = store.createJob(id);
        worker.run(tenantId, jobId, source, connector);
        return Map.of("jobId", jobId);
    }

    @GetMapping("/jobs/{id}")
    public IngestionStore.Job job(@PathVariable UUID id) {
        return store.findJob(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}