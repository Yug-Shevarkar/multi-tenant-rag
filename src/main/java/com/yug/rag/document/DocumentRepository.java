package com.yug.rag.document;

import com.yug.rag.tenant.TenantDb;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class DocumentRepository {

    private static final String SELECT =
            "SELECT id, data_source_id, external_id, content_hash FROM documents WHERE tenant_id = :tenant";

    private final TenantDb db;

    public DocumentRepository(TenantDb db) {
        this.db = db;
    }

    public UUID insert(UUID dataSourceId, String externalId, String contentHash) {
        UUID id = UUID.randomUUID();
        db.execute((jdbc, tenant) -> jdbc.sql("""
                        INSERT INTO documents (id, tenant_id, data_source_id, external_id, content_hash)
                        VALUES (:id, :tenant, :source, :external, :hash)
                        """)
                .param("id", id)
                .param("tenant", tenant)
                .param("source", dataSourceId)
                .param("external", externalId)
                .param("hash", contentHash)
                .update());
        return id;
    }

    public List<Document> findAll() {
        return db.execute((jdbc, tenant) -> jdbc.sql(SELECT)
                .param("tenant", tenant)
                .query((rs, row) -> map(rs))
                .list());
    }

    public Optional<Document> findById(UUID id) {
        return db.execute((jdbc, tenant) -> jdbc.sql(SELECT + " AND id = :id")
                .param("tenant", tenant)
                .param("id", id)
                .query((rs, row) -> map(rs))
                .optional());
    }

    private static Document map(ResultSet rs) throws SQLException {
        return new Document(rs.getObject("id", UUID.class), rs.getObject("data_source_id", UUID.class),
                rs.getString("external_id"), rs.getString("content_hash"));
    }
}