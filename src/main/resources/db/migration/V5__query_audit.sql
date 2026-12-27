CREATE TABLE query_audit (
                             id         UUID PRIMARY KEY,
                             tenant_id  UUID        NOT NULL REFERENCES tenants (id),
                             user_id    UUID        NOT NULL,
                             question   TEXT        NOT NULL,
                             answered   BOOLEAN     NOT NULL,
                             cited      TEXT        NOT NULL,
                             latency_ms BIGINT      NOT NULL,
                             created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- an audit log: the app may add and read rows, but not change or delete them
GRANT SELECT, INSERT ON query_audit TO rag_app;

ALTER TABLE query_audit ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON query_audit
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);