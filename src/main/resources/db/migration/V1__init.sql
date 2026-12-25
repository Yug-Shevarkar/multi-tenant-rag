CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE tenants (
                         id         UUID PRIMARY KEY,
                         name       VARCHAR(100) NOT NULL,
                         slug       VARCHAR(50)  NOT NULL UNIQUE,
                         created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE users (
                       id            UUID PRIMARY KEY,
                       tenant_id     UUID         NOT NULL REFERENCES tenants (id),
                       email         VARCHAR(150) NOT NULL,
                       password_hash VARCHAR(100) NOT NULL,
                       created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
                       UNIQUE (tenant_id, email)
);

CREATE TABLE data_sources (
                              id         UUID PRIMARY KEY,
                              tenant_id  UUID         NOT NULL REFERENCES tenants (id),
                              name       VARCHAR(100) NOT NULL,
                              type       VARCHAR(20)  NOT NULL,
                              config     TEXT         NOT NULL,
                              created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
                              UNIQUE (tenant_id, id)
);

CREATE TABLE documents (
                           id             UUID PRIMARY KEY,
                           tenant_id      UUID         NOT NULL REFERENCES tenants (id),
                           data_source_id UUID         NOT NULL,
                           external_id    VARCHAR(255) NOT NULL,
                           content_hash   VARCHAR(64)  NOT NULL,
                           updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
                           UNIQUE (tenant_id, id),
                           UNIQUE (tenant_id, data_source_id, external_id),
                           FOREIGN KEY (tenant_id, data_source_id) REFERENCES data_sources (tenant_id, id)
);

CREATE TABLE chunks (
                        id          UUID PRIMARY KEY,
                        tenant_id   UUID  NOT NULL,
                        document_id UUID  NOT NULL,
                        chunk_index INT   NOT NULL,
                        content     TEXT  NOT NULL,
                        metadata    JSONB NOT NULL DEFAULT '{}',
                        embedding   VECTOR(768),
                        FOREIGN KEY (tenant_id, document_id) REFERENCES documents (tenant_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_chunks_tenant ON chunks (tenant_id);