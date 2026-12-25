package com.yug.rag.ingestion;

import com.yug.rag.connector.Connector;
import com.yug.rag.connector.SourceRecord;
import com.yug.rag.datasource.SourceConfig;
import com.yug.rag.search.Embedder;
import com.yug.rag.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class IngestionWorker {

    private static final Logger log = LoggerFactory.getLogger(IngestionWorker.class);

    private final IngestionStore store;
    private final JsonMapper json;
    private final Embedder embedder;

    public IngestionWorker(IngestionStore store, JsonMapper json, Embedder embedder) {
        this.store = store;
        this.json = json;
        this.embedder = embedder;
    }

    @Async
    public void run(UUID tenantId, UUID jobId, SourceConfig source, Connector connector) {
        // this is another thread, so the tenant must be set again
        TenantContext.set(tenantId);
        int processed = 0;
        int skipped = 0;
        try {
            for (SourceRecord record : connector.fetch(Instant.EPOCH)) {
                if (ingest(source, connector.origin(), record)) {
                    processed++;
                } else {
                    skipped++;
                }
            }
            store.finishJob(jobId, "COMPLETED", processed, skipped, null);
        } catch (Exception e) {
            log.error("Ingestion job {} failed", jobId, e);
            store.finishJob(jobId, "FAILED", processed, skipped, "Ingestion failed, see server logs");
        } finally {
            TenantContext.clear();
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