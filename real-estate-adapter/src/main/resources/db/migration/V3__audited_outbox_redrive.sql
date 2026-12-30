-- Immutable, tenant-scoped evidence for operator-authorized outbox recovery.
CREATE TABLE real_estate_outbox_redrive_audit (
    tenant_id UUID NOT NULL,
    idempotency_key_hash CHAR(64) NOT NULL CHECK (idempotency_key_hash ~ '^[0-9a-f]{64}$'),
    request_fingerprint CHAR(64) NOT NULL CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    event_id UUID NOT NULL REFERENCES real_estate_outbox_event(event_id) ON DELETE RESTRICT,
    actor_id VARCHAR(200) NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    redriven_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, idempotency_key_hash)
);

CREATE INDEX real_estate_outbox_redrive_audit_event_idx
    ON real_estate_outbox_redrive_audit (tenant_id, event_id, redriven_at DESC);

CREATE FUNCTION real_estate_reject_outbox_redrive_audit_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'outbox redrive audit is append-only';
END;
$$;

CREATE TRIGGER real_estate_outbox_redrive_audit_no_update_delete
BEFORE UPDATE OR DELETE ON real_estate_outbox_redrive_audit
FOR EACH ROW EXECUTE FUNCTION real_estate_reject_outbox_redrive_audit_mutation();

CREATE TRIGGER real_estate_outbox_redrive_audit_no_truncate
BEFORE TRUNCATE ON real_estate_outbox_redrive_audit
FOR EACH STATEMENT EXECUTE FUNCTION real_estate_reject_outbox_redrive_audit_mutation();
