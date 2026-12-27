-- Forward-only schema for tenant-scoped parcels, immutable lineage, idempotency and outbox.
-- PostgreSQL 15+; geometry is intentionally not stored here (Idrisi owns geospatial services).

CREATE TABLE real_estate_land_parcel (
    tenant_id UUID NOT NULL,
    parcel_id UUID NOT NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN ('RECORDED', 'ACTIVE', 'SUPERSEDED', 'RETIRED')),
    revision BIGINT NOT NULL CHECK (revision >= 1),
    external_scheme VARCHAR(160),
    external_jurisdiction VARCHAR(160),
    external_issuing_authority VARCHAR(240),
    external_identifier VARCHAR(240),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, parcel_id),
    CHECK (updated_at >= created_at),
    CHECK (
        (external_scheme IS NULL AND external_jurisdiction IS NULL
            AND external_issuing_authority IS NULL AND external_identifier IS NULL)
        OR
        (external_scheme IS NOT NULL AND external_jurisdiction IS NOT NULL
            AND external_issuing_authority IS NOT NULL AND external_identifier IS NOT NULL)
    )
);

CREATE TABLE real_estate_parcel_lineage (
    tenant_id UUID NOT NULL,
    lineage_id UUID NOT NULL,
    transformation_type VARCHAR(24) NOT NULL CHECK (transformation_type IN ('SUBDIVISION', 'AMALGAMATION')),
    effective_at TIMESTAMPTZ NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    authority_reference VARCHAR(500),
    PRIMARY KEY (tenant_id, lineage_id),
    CHECK (recorded_at >= effective_at)
);

CREATE TABLE real_estate_parcel_lineage_source (
    tenant_id UUID NOT NULL,
    lineage_id UUID NOT NULL,
    ordinal SMALLINT NOT NULL CHECK (ordinal >= 0),
    parcel_id UUID NOT NULL,
    PRIMARY KEY (tenant_id, lineage_id, ordinal),
    UNIQUE (tenant_id, lineage_id, parcel_id),
    FOREIGN KEY (tenant_id, lineage_id)
        REFERENCES real_estate_parcel_lineage (tenant_id, lineage_id) ON DELETE RESTRICT,
    FOREIGN KEY (tenant_id, parcel_id)
        REFERENCES real_estate_land_parcel (tenant_id, parcel_id) ON DELETE RESTRICT
);

CREATE TABLE real_estate_parcel_lineage_successor (
    tenant_id UUID NOT NULL,
    lineage_id UUID NOT NULL,
    ordinal SMALLINT NOT NULL CHECK (ordinal >= 0),
    parcel_id UUID NOT NULL,
    PRIMARY KEY (tenant_id, lineage_id, ordinal),
    UNIQUE (tenant_id, lineage_id, parcel_id),
    FOREIGN KEY (tenant_id, lineage_id)
        REFERENCES real_estate_parcel_lineage (tenant_id, lineage_id) ON DELETE RESTRICT,
    FOREIGN KEY (tenant_id, parcel_id)
        REFERENCES real_estate_land_parcel (tenant_id, parcel_id) ON DELETE RESTRICT
);

CREATE TABLE real_estate_parcel_transformation_idempotency (
    tenant_id UUID NOT NULL,
    idempotency_key VARCHAR(200) NOT NULL,
    request_fingerprint VARCHAR(64) NOT NULL CHECK (length(request_fingerprint) = 64),
    lineage_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, idempotency_key),
    UNIQUE (tenant_id, lineage_id),
    FOREIGN KEY (tenant_id, lineage_id)
        REFERENCES real_estate_parcel_lineage (tenant_id, lineage_id) ON DELETE RESTRICT
);

CREATE TABLE real_estate_outbox_event (
    event_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    aggregate_type VARCHAR(120) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(200) NOT NULL,
    schema_version INTEGER NOT NULL CHECK (schema_version >= 1),
    payload JSONB NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    available_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    lease_owner VARCHAR(200),
    lease_until TIMESTAMPTZ,
    published_at TIMESTAMPTZ,
    last_error TEXT,
    CHECK ((lease_owner IS NULL) = (lease_until IS NULL))
);

CREATE INDEX real_estate_parcel_lineage_source_parcel_idx
    ON real_estate_parcel_lineage_source (tenant_id, parcel_id);
CREATE INDEX real_estate_parcel_lineage_successor_parcel_idx
    ON real_estate_parcel_lineage_successor (tenant_id, parcel_id);
CREATE INDEX real_estate_outbox_pending_idx
    ON real_estate_outbox_event (available_at, occurred_at)
    WHERE published_at IS NULL;
