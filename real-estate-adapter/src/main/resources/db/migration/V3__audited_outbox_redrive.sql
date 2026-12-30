-- Immutable, tenant-scoped evidence for operator-authorized outbox recovery.
ALTER TABLE real_estate_outbox_event
    ADD CONSTRAINT real_estate_outbox_tenant_event_unique UNIQUE (tenant_id, event_id);

CREATE TABLE real_estate_outbox_redrive_audit (
    tenant_id UUID NOT NULL,
    idempotency_key_hash CHAR(64) NOT NULL CHECK (idempotency_key_hash ~ '^[0-9a-f]{64}$'),
    request_fingerprint CHAR(64) NOT NULL CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    event_id UUID NOT NULL,
    FOREIGN KEY (tenant_id, event_id)
        REFERENCES real_estate_outbox_event (tenant_id, event_id) ON DELETE RESTRICT,
    actor_id VARCHAR(200) NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    redriven_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, idempotency_key_hash)
);

CREATE INDEX real_estate_outbox_redrive_audit_event_idx
    ON real_estate_outbox_redrive_audit (tenant_id, event_id, redriven_at DESC);

-- Prevent ordinary UPDATE/DELETE statements from changing audit evidence.
-- Runtime roles should not receive TRUNCATE or table-owner privileges.
CREATE RULE real_estate_outbox_redrive_audit_no_update AS
    ON UPDATE TO real_estate_outbox_redrive_audit DO INSTEAD NOTHING;

CREATE RULE real_estate_outbox_redrive_audit_no_delete AS
    ON DELETE TO real_estate_outbox_redrive_audit DO INSTEAD NOTHING;
