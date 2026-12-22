-- CalenSync V1: Immutable Versioned Calendar Snapshots, Pre-computed Windows, Outbox, DLQ & Audit Log

CREATE TABLE dataset_revisions (
    id              BIGSERIAL PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    dataset_key     VARCHAR(64)  NOT NULL,
    version_hash    VARCHAR(64)  NOT NULL,
    effective_from  TIMESTAMPTZ  NOT NULL,
    effective_to    TIMESTAMPTZ,
    etag            VARCHAR(128),
    payload_sha256  VARCHAR(64)  NOT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_revision_tenant_dataset_version UNIQUE (tenant_id, dataset_key, version_hash)
);

CREATE INDEX idx_revisions_lookup
    ON dataset_revisions (tenant_id, dataset_key, effective_from DESC)
    WHERE status = 'ACTIVE';

CREATE TABLE calendar_entries (
    id              BIGSERIAL PRIMARY KEY,
    revision_id     BIGINT       NOT NULL REFERENCES dataset_revisions (id) ON DELETE CASCADE,
    entry_date      DATE         NOT NULL,
    day_type        VARCHAR(16)  NOT NULL,
    entry_name      VARCHAR(128) NOT NULL,
    early_cut_off   TIME,
    CONSTRAINT uq_entry_revision_date UNIQUE (revision_id, entry_date)
);

CREATE TABLE business_day_windows (
    id              BIGSERIAL PRIMARY KEY,
    revision_id     BIGINT       NOT NULL REFERENCES dataset_revisions (id) ON DELETE CASCADE,
    window_date     DATE         NOT NULL,
    is_open         BOOLEAN      NOT NULL,
    day_type        VARCHAR(16)  NOT NULL,
    effective_cut_off TIME,
    note            VARCHAR(128),
    CONSTRAINT uq_window_revision_date UNIQUE (revision_id, window_date)
);

CREATE TABLE outbox_events (
    id              BIGSERIAL PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    event_type      VARCHAR(64)  NOT NULL,
    payload         JSONB        NOT NULL,
    published_at    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_outbox_unpublished ON outbox_events (created_at) WHERE published_at IS NULL;

CREATE TABLE ingestion_dlq (
    id              BIGSERIAL PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    dataset_key     VARCHAR(64)  NOT NULL,
    source_name     VARCHAR(64)  NOT NULL,
    raw_payload     TEXT         NOT NULL,
    error_reason    TEXT         NOT NULL,
    received_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE audit_logs (
    id              BIGSERIAL PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    actor           VARCHAR(128) NOT NULL,
    action          VARCHAR(64)  NOT NULL,
    resource_ref    VARCHAR(256) NOT NULL,
    details         JSONB,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
