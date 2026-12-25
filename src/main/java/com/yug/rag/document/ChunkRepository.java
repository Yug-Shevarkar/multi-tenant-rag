package com.yug.rag.document;

import com.yug.rag.tenant.TenantDb;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class ChunkRepository {

    private final TenantDb db;

    public ChunkRepository(TenantDb db) {
        this.db = db;
    }

    public void insert(UUID documentId, int index, String content) {
        db.execute((jdbc, tenant) -> jdbc.sql("""
                        INSERT INTO chunks (id, tenant_id, document_id, chunk_index, content)
                        VALUES (:id, :tenant, :document, :index, :content)
                        """)
                .param("id", UUID.randomUUID())
                .param("tenant", tenant)
                .param("document", documentId)
                .param("index", index)
                .param("content", content)
                .update());
    }

    public List<String> findContent(UUID documentId) {
        return db.execute((jdbc, tenant) -> jdbc.sql("""
                        SELECT content FROM chunks
                        WHERE tenant_id = :tenant AND document_id = :document ORDER BY chunk_index
                        """)
                .param("tenant", tenant)
                .param("document", documentId)
                .query(String.class)
                .list());
    }
}