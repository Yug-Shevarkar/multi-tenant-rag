package com.yug.rag.ingestion;

import com.yug.rag.connector.Connector;
import com.yug.rag.connector.SourceRecord;
import com.yug.rag.datasource.SourceConfig;
import com.yug.rag.quota.QuotaExceededException;
import com.yug.rag.quota.QuotaService;
import com.yug.rag.search.Embedder;
import com.yug.rag.tenant.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class IngestionWorker {

    private static final Logger log = LoggerFactory.getLogger(IngestionWorker.class);

    private final IngestionStore store;
    private final SyncStore sync;
    private final QuotaService quota;
    private final JsonMapper json;
    private final Embedder embedder;
    private final MeterRegistry meters;
    private final int maxAttempts;
    private final long retryDelayMs;

    public IngestionWorker(IngestionStore store, SyncStore sync, QuotaService quota, JsonMapper json,
                           Embedder embedder, MeterRegistry meters,
                           @Value("${app.sync.max-attempts}") int maxAttempts,
                           @Value("${app.sync.retry-delay-ms}") long retryDelayMs) {
        this.store = store;
        this.sync = sync;
        this.quota = quota;
        this.json = json;
        this.embedder = embedder;
        this.meters = meters;
        this.maxAttempts = maxAttempts;
        this.retryDelayMs = retryDelayMs;
    }

    @Async
    public void run(UUID tenantId, UUID jobId, SourceConfig source, Connector connector) {
        // this is another thread, so the tenant must be set again
        TenantContext.set(tenantId);
        Timer.Sample timer = Timer.start(meters);
        Set<String> changed = new HashSet<>();
        int skipped = 0;
        String status = "FAILED";
        String error = "Ingestion failed, see server logs";
        try {
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                try {
                    skipped = 0;
                    Instant watermark = sync.watermark(source.getId()).orElse(null);
                    // 1 second overlap; unchanged records are skipped by their hash
                    Instant since = watermark == null ? Instant.EPOCH : watermark.minusSeconds(1);
                    Instant newest = watermark;
                    for (SourceRecord record : connector.fetch(since)) {
                        if (ingest(source, connector.origin(), record)) {
                            changed.add(record.id());
                        } else if (!changed.contains(record.id())) {
                            skipped++;
                        }
                        if (newest == null || record.updatedAt().isAfter(newest)) {
                            newest = record.updatedAt();
                        }
                    }
                    if (newest != null) {
                        sync.saveWatermark(source.getId(), newest);
                    }
                    status = "COMPLETED";
                    error = null;
                    break;
                } catch (QuotaExceededException e) {
                    error = e.getMessage();
                    break;
                } catch (Exception e) {
                    log.warn("Job {} attempt {} of {} failed", jobId, attempt, maxAttempts, e);
                    if (attempt < maxAttempts) {
                        pause(retryDelayMs * attempt);
                    }
                }
            }
        } finally {
            sync.unlock(source.getId());
            store.finishJob(jobId, status, changed.size(), skipped, error);
            timer.stop(meters.timer("rag.ingestion.duration", "status", status));
            TenantContext.clear();
        }
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private boolean ingest(SourceConfig source, String origin, SourceRecord record) {
        String text = record.fields().entrySet().stream()
                .filter(field -> field.getValue() != null)
                .map(field -> field.getKey() + ": " + TextCleaner.clean(field.getValue().toString()))
                .collect(Collectors.joining("\n"));
        String hash = sha256(text);
        if (!store.needsIndexing(source.getId(), record.id(), hash)) {
            return false;
        }
        quota.checkDocument(source.getId(), record.id());
        List<String> chunks = Chunker.split(text);
        List<String> metadata = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            metadata.add(json.writeValueAsString(Map.of(
                    "sourceName", source.getName(), "sourceType", source.getType(),
                    "origin", origin, "recordId", record.id(), "chunk", i)));
        }
        store.saveDocument(source.getId(), record.id(), hash, chunks, metadata, embedder.documents(chunks));
        return true;
    }

    private static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}