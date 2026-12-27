package com.yug.rag.ingestion;

import com.yug.rag.datasource.DataSourceService;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class IngestionController {

    public record ScheduleRequest(String cron) {
    }

    private final DataSourceService sources;
    private final IngestionStore store;
    private final SyncStore sync;
    private final SyncService service;

    public IngestionController(DataSourceService sources, IngestionStore store, SyncStore sync,
                               SyncService service) {
        this.sources = sources;
        this.store = store;
        this.sync = sync;
        this.service = service;
    }

    @PostMapping("/data-sources/{id}/ingest")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, UUID> ingest(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID jobId = service.start(tenant(jwt), id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Already syncing"));
        return Map.of("jobId", jobId);
    }

    // cron has 6 fields, for example "0 */15 * * * *"; empty turns the schedule off
    @PutMapping("/data-sources/{id}/schedule")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void schedule(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                         @RequestBody ScheduleRequest request) {
        String cron = request.cron() == null || request.cron().isBlank() ? null : request.cron().strip();
        if (cron != null && (cron.length() > 100 || !CronExpression.isValidExpression(cron))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cron expression");
        }
        sources.find(tenant(jwt), id);
        sync.setCron(tenant(jwt), id, cron);
    }

    @GetMapping("/jobs/{id}")
    public IngestionStore.Job job(@PathVariable UUID id) {
        return store.findJob(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private UUID tenant(Jwt jwt) {
        return UUID.fromString(jwt.getClaimAsString("tenant_id"));
    }
}