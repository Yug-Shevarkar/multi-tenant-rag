package com.yug.rag.quota;

import com.yug.rag.tenant.TenantDb;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class QuotaService {

    public record Usage(int queries, long tokens, int documents) {
    }

    private final TenantDb db;
    private final int maxDocuments;
    private final int queriesPerDay;
    private final long tokensPerDay;

    public QuotaService(TenantDb db,
                        @Value("${app.quota.max-documents}") int maxDocuments,
                        @Value("${app.quota.queries-per-day}") int queriesPerDay,
                        @Value("${app.quota.tokens-per-day}") long tokensPerDay) {
        this.db = db;
        this.maxDocuments = maxDocuments;
        this.queriesPerDay = queriesPerDay;
        this.tokensPerDay = tokensPerDay;
    }

    // one statement checks and counts, so parallel requests cannot slip past the limit
    public void startQuery() {
        boolean allowed = db.execute((jdbc, tenant) -> jdbc.sql("""
                        INSERT INTO usage_daily (tenant_id, day, queries) VALUES (:tenant, CURRENT_DATE, 1)
                        ON CONFLICT (tenant_id, day) DO UPDATE SET queries = usage_daily.queries + 1
                        WHERE usage_daily.queries < :queries AND usage_daily.tokens < :tokens
                        RETURNING queries
                        """)
                .param("tenant", tenant).param("queries", queriesPerDay).param("tokens", tokensPerDay)
                .query(Integer.class)
                .optional()
                .isPresent());
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Daily quota reached");
        }
    }

    public void addTokens(long tokens) {
        db.execute((jdbc, tenant) -> jdbc.sql("""
                        UPDATE usage_daily SET tokens = tokens + :tokens
                        WHERE tenant_id = :tenant AND day = CURRENT_DATE
                        """)
                .param("tokens", tokens).param("tenant", tenant)
                .update());
    }

    public void checkDocument(UUID sourceId, String externalId) {
        boolean allowed = db.execute((jdbc, tenant) -> {
            int existing = jdbc.sql("""
                            SELECT count(*) FROM documents
                            WHERE tenant_id = :tenant AND data_source_id = :source AND external_id = :external
                            """)
                    .param("tenant", tenant).param("source", sourceId).param("external", externalId)
                    .query(Integer.class).single();
            return existing > 0 || countDocuments() < maxDocuments;
        });
        if (!allowed) {
            throw new QuotaExceededException("Document quota reached");
        }
    }

    public Usage today() {
        return db.execute((jdbc, tenant) -> {
            int documents = countDocuments();
            return jdbc.sql("SELECT queries, tokens FROM usage_daily WHERE tenant_id = :tenant AND day = CURRENT_DATE")
                    .param("tenant", tenant)
                    .query((rs, row) -> new Usage(rs.getInt("queries"), rs.getLong("tokens"), documents))
                    .optional()
                    .orElse(new Usage(0, 0, documents));
        });
    }

    private int countDocuments() {
        return db.execute((jdbc, tenant) -> jdbc.sql("SELECT count(*) FROM documents WHERE tenant_id = :tenant")
                .param("tenant", tenant)
                .query(Integer.class).single());
    }
}