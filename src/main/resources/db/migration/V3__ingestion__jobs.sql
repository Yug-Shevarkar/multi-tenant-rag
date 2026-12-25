CREATE TABLE ingestion_jobs (
                                id             UUID PRIMARY KEY,
                                tenant_id      UUID        NOT NULL,
                                data_source_id UUID        NOT NULL,
                                status         VARCHAR(20) NOT NULL,
                                processed      INT         NOT NULL DEFAULT 0,
                                skipped        INT         NOT NULL DEFAULT 0,
                                error          VARCHAR(500),
                                created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
                                finished_at    TIMESTAMPTZ,
                                FOREIGN KEY (tenant_id, data_source_id) REFERENCES data_sources (tenant_id, id)
);

GRANT SELECT, INSERT, UPDATE, DELETE ON ingestion_jobs TO rag_app;

ALTER TABLE ingestion_jobs ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON ingestion_jobs
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);