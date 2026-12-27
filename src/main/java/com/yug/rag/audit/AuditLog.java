package com.yug.rag.audit;

import com.yug.rag.tenant.TenantDb;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public class AuditLog {

    public record Entry(String question, boolean answered, String cited, long latencyMs, OffsetDateTime createdAt) {
    }

    private final TenantDb db;

    public AuditLog(TenantDb db) {
        this.db = db;
    }

    public void record(UUID userId, String question, boolean answered, String cited, long latencyMs) {
        db.execute((jdbc, tenant) -> jdbc.sql("""
                        INSERT INTO query_audit (id, tenant_id, user_id, question, answered, cited, latency_ms)
                        VALUES (:id, :tenant, :user, :question, :answered, :cited, :latency)
                        """)
                .param("id", UUID.randomUUID()).param("tenant", tenant).param("user", userId)
                .param("question", question).param("answered", answered)
                .param("cited", cited).param("latency", latencyMs)
                .update());
    }

    public List<Entry> latest() {
        return db.execute((jdbc, tenant) -> jdbc.sql("""
                        SELECT question, answered, cited, latency_ms, created_at FROM query_audit
                        WHERE tenant_id = :tenant ORDER BY created_at DESC LIMIT 50
                        """)
                .param("tenant", tenant)
                .query((rs, row) -> new Entry(rs.getString("question"), rs.getBoolean("answered"),
                        rs.getString("cited"), rs.getLong("latency_ms"),
                        rs.getObject("created_at", OffsetDateTime.class)))
                .list());
    }
}