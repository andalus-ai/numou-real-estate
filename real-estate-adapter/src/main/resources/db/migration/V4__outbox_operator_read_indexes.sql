-- Cover bounded tenant-scoped keyset inspection without scanning unrelated tenants.
CREATE INDEX real_estate_outbox_dead_letter_tenant_page_idx
    ON real_estate_outbox_event (tenant_id, occurred_at DESC, event_id DESC)
    WHERE dead_lettered_at IS NOT NULL AND published_at IS NULL;

CREATE INDEX real_estate_outbox_dead_letter_type_page_idx
    ON real_estate_outbox_event (tenant_id, event_type, occurred_at DESC, event_id DESC)
    WHERE dead_lettered_at IS NOT NULL AND published_at IS NULL;

CREATE INDEX real_estate_outbox_redrive_history_page_idx
    ON real_estate_outbox_redrive_audit
       (tenant_id, redriven_at DESC, event_id DESC, idempotency_key_hash DESC);
