package com.yug.rag.ingestion;

import com.yug.rag.connector.Connector;
import com.yug.rag.datasource.DataSourceService;
import com.yug.rag.datasource.SourceConfig;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class SyncService {

    private final DataSourceService sources;
    private final IngestionStore store;
    private final SyncStore sync;
    private final IngestionWorker worker;

    public SyncService(DataSourceService sources, IngestionStore store, SyncStore sync, IngestionWorker worker) {
        this.sources = sources;
        this.store = store;
        this.sync = sync;
        this.worker = worker;
    }

    // the caller must have set TenantContext; empty means this source is already syncing
    public Optional<UUID> start(UUID tenantId, UUID sourceId) {
        SourceConfig source = sources.find(tenantId, sourceId);
        Connector connector = sources.connector(tenantId, sourceId);
        if (!sync.tryLock(sourceId)) {
            return Optional.empty();
        }
        try {
            UUID jobId = store.createJob(sourceId);
            sync.markRun(sourceId);
            worker.run(tenantId, jobId, source, connector);
            return Optional.of(jobId);
        } catch (RuntimeException e) {
            sync.unlock(sourceId);
            throw e;
        }
    }
}