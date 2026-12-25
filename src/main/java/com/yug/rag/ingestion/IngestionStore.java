package com.yug.rag.ingestion;

import com.yug.rag.tenant.TenantDb;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class IngestionStore {

    public record Job(UUID id, UUID dataSourceId, String status, int processed, int skipped, String error) {
    }

    private final TenantDb db;

    public IngestionStore(TenantDb db) {
        this.db = db;
    }

    public UUID createJob(UUID sourceId) {
        UUID id = UUID.randomUUID();
        db.execute((jdbc, tenant) -> jdbc.sql("""
                        INSERT INTO ingestion_jobs (id, tenant_id, data_source_id, status)
                        VALUES (:id, :tenant, :source, 'RUNNING')
                        """)
                .param("id", id).param("tenant", tenant).param("source", sourceId)
                .update());
        return id;
    }

    public void finishJob(UUID id, String status, int processed, int skipped, String error) {
        db.execute((jdbc, tenant) -> jdbc.sql("""
                        UPDATE ingestion_jobs SET status = :status, processed = :processed,
                        skipped = :skipped, error = :error, finished_at = now()
                        WHERE id = :id AND tenant_id = :tenant
                        """)
                .param("status", status).param("processed", processed).param("skipped", skipped)
                .param("error", error).param("id", id).param("tenant", tenant)
                .update());
    }

    public Optional<Job> findJob(UUID id) {
        return db.execute((jdbc, tenant) -> jdbc.sql("""
                        SELECT id, data_source_id, status, processed, skipped, error
                        FROM ingestion_jobs WHERE id = :id AND tenant_id = :tenant
                        """)
                .param("id", id).param("tenant", tenant)
                .query((rs, row) -> new Job(rs.getObject("id", UUID.class),
                        rs.getObject("data_source_id", UUID.class), rs.getString("status"),
                        rs.getInt("processed"), rs.getInt("skipped"), rs.getString("error")))
                .optional());
    }

    // true for new or changed content, and for chunks that have no embedding yet
    public boolean needsIndexing(UUID sourceId, String externalId, String hash) {
        return db.execute((jdbc, tenant) -> jdbc.sql("""
                        SELECT count(*) FROM documents d
                        WHERE d.tenant_id = :tenant AND d.data_source_id = :source
                          AND d.external_id = :external AND d.content_hash = :hash
                          AND NOT EXISTS (SELECT 1 FROM chunks c
                                          WHERE c.document_id = d.id AND c.embedding IS NULL)
                        """)
                .param("tenant", tenant).param("source", sourceId)
                .param("external", externalId).param("hash", hash)
                .query(Integer.class)
                .single() == 0);
    }

    public void saveDocument(UUID sourceId, String externalId, String hash,
                             List<String> chunks, List<String> metadata, List<String> embeddings) {
        db.execute((jdbc, tenant) -> {
            UUID documentId = jdbc.sql("""
                            INSERT INTO documents (id, tenant_id, data_source_id, external_id, content_hash)
                            VALUES (:id, :tenant, :source, :external, :hash)
                            ON CONFLICT (tenant_id, data_source_id, external_id)
                            DO UPDATE SET content_hash = excluded.content_hash, updated_at = now()
                            RETURNING id
                            """)
                    .param("id", UUID.randomUUID()).param("tenant", tenant).param("source", sourceId)
                    .param("external", externalId).param("hash", hash)
                    .query((rs, row) -> rs.getObject("id", UUID.class))
                    .single();
            jdbc.sql("DELETE FROM chunks WHERE tenant_id = :tenant AND document_id = :document")
                    .param("tenant", tenant).param("document", documentId)
                    .update();
            for (int i = 0; i < chunks.size(); i++) {
                jdbc.sql("""
                                INSERT INTO chunks (id, tenant_id, document_id, chunk_index, content,
                                                    metadata, embedding)
                                VALUES (:id, :tenant, :document, :index, :content,
                                        CAST(:metadata AS jsonb), CAST(:embedding AS vector))
                                """)
                        .param("id", UUID.randomUUID()).param("tenant", tenant).param("document", documentId)
                        .param("index", i).param("content", chunks.get(i))
                        .param("metadata", metadata.get(i)).param("embedding", embeddings.get(i))
                        .update();
            }
            return documentId;
        });
    }
}