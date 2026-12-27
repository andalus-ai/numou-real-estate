-- Add fencing and poison-event state without rewriting the already-applied V1 schema.
ALTER TABLE real_estate_outbox_event
    ADD COLUMN lease_token UUID,
    ADD COLUMN dead_lettered_at TIMESTAMPTZ;

ALTER TABLE real_estate_outbox_event
    ADD CONSTRAINT real_estate_outbox_lease_state_check
    CHECK (
        (lease_owner IS NULL AND lease_until IS NULL AND lease_token IS NULL)
        OR
        (lease_owner IS NOT NULL AND lease_until IS NOT NULL AND lease_token IS NOT NULL)
    );

CREATE INDEX real_estate_outbox_claim_idx
    ON real_estate_outbox_event (available_at, occurred_at)
    WHERE published_at IS NULL AND dead_lettered_at IS NULL;
