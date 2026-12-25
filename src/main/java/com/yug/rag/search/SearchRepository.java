package com.yug.rag.search;

import com.yug.rag.tenant.TenantDb;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class SearchRepository {

    // Reciprocal Rank Fusion: a chunk scores higher when it ranks well in either list
    private static final String HYBRID = """
            WITH vector_hits AS (
                SELECT id, row_number() OVER (ORDER BY embedding <=> CAST(:embedding AS vector)) AS position
                FROM chunks
                WHERE tenant_id = :tenant AND embedding IS NOT NULL
                ORDER BY embedding <=> CAST(:embedding AS vector)
                LIMIT 20
            ),
            words AS (
                SELECT CAST(replace(CAST(plainto_tsquery('english', :query) AS text), '&', '|') AS tsquery) AS q
            ),
            keyword_hits AS (
                SELECT id, row_number() OVER (ORDER BY ts_rank(search_text, words.q) DESC) AS position
                FROM chunks, words
                WHERE tenant_id = :tenant AND search_text @@ words.q
                ORDER BY ts_rank(search_text, words.q) DESC
                LIMIT 20
            )
            SELECT c.id, c.document_id, c.content, CAST(c.metadata AS text) AS metadata,
                   COALESCE(1.0 / (60 + v.position), 0) + COALESCE(1.0 / (60 + k.position), 0) AS score,
                   1 - (c.embedding <=> CAST(:embedding AS vector)) AS similarity
            FROM vector_hits v
            FULL JOIN keyword_hits k ON k.id = v.id
            JOIN chunks c ON c.id = COALESCE(v.id, k.id)
            WHERE c.tenant_id = :tenant
            ORDER BY score DESC
            LIMIT :limit
            """;

    private final TenantDb db;

    public SearchRepository(TenantDb db) {
        this.db = db;
    }

    public List<SearchResult> hybrid(String query, String embedding, int limit) {
        return db.execute((jdbc, tenant) -> {
            // keeps the index searching until enough rows of this tenant are found
            jdbc.sql("SELECT set_config('hnsw.iterative_scan', 'strict_order', true)")
                    .query(String.class).single();
            return jdbc.sql(HYBRID)
                    .param("tenant", tenant)
                    .param("query", query)
                    .param("embedding", embedding)
                    .param("limit", limit)
                    .query((rs, row) -> new SearchResult(rs.getObject("id", UUID.class),
                            rs.getObject("document_id", UUID.class), rs.getString("content"),
                            rs.getString("metadata"), rs.getDouble("score"), rs.getDouble("similarity")))
                    .list();
        });
    }
}