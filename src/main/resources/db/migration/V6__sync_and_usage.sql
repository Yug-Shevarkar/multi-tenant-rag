ALTER TABLE data_sources ADD COLUMN sync_cron VARCHAR(100);
ALTER TABLE data_sources ADD COLUMN last_run_at TIMESTAMPTZ;
ALTER TABLE data_sources ADD COLUMN watermark TIMESTAMPTZ;

CREATE TABLE usage_daily (
                             tenant_id UUID   NOT NULL REFERENCES tenants (id),
                             day       DATE   NOT NULL,
                             queries   INT    NOT NULL DEFAULT 0,
                             tokens    BIGINT NOT NULL DEFAULT 0,
                             PRIMARY KEY (tenant_id, day)
);

GRANT SELECT, INSERT, UPDATE ON usage_daily TO rag_app;

ALTER TABLE usage_daily ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON usage_daily
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);