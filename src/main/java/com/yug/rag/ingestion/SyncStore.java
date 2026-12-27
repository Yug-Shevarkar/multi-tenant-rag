package com.yug.rag.ingestion;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SyncStore {

    public record Schedule(UUID sourceId, UUID tenantId, String cron, OffsetDateTime lastRun) {
    }

    private final Set<UUID> running = ConcurrentHashMap.newKeySet();
    private final JdbcClient jdbc;

    public SyncStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean tryLock(UUID sourceId) {
        return running.add(sourceId);
    }

    public void unlock(UUID sourceId) {
        running.remove(sourceId);
    }

    public List<Schedule> scheduled() {
        return jdbc.sql("SELECT id, tenant_id, sync_cron, last_run_at FROM data_sources WHERE sync_cron IS NOT NULL")
                .query((rs, row) -> new Schedule(rs.getObject("id", UUID.class),
                        rs.getObject("tenant_id", UUID.class), rs.getString("sync_cron"),
                        rs.getObject("last_run_at", OffsetDateTime.class)))
                .list();
    }

    public void setCron(UUID tenantId, UUID sourceId, String cron) {
        jdbc.sql("UPDATE data_sources SET sync_cron = :cron WHERE id = :id AND tenant_id = :tenant")
                .param("cron", cron).param("id", sourceId).param("tenant", tenantId)
                .update();
    }

    public void markRun(UUID sourceId) {
        jdbc.sql("UPDATE data_sources SET last_run_at = now() WHERE id = :id")
                .param("id", sourceId)
                .update();
    }

    public Optional<Instant> watermark(UUID sourceId) {
        return jdbc.sql("SELECT watermark FROM data_sources WHERE id = :id")
                .param("id", sourceId)
                .query((rs, row) -> Optional.ofNullable(rs.getObject(1, OffsetDateTime.class))
                        .map(OffsetDateTime::toInstant))
                .single();
    }

    public void saveWatermark(UUID sourceId, Instant watermark) {
        jdbc.sql("UPDATE data_sources SET watermark = :watermark WHERE id = :id")
                .param("watermark", watermark.atOffset(ZoneOffset.UTC)).param("id", sourceId)
                .update();
    }
}