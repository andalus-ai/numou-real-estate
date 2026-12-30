package tech.kayys.numou.realestate.spi.outbox;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Stable keyset position for immutable redrive audit history. */
public record OutboxRedriveHistoryCursor(Instant redrivenAt, UUID eventId, String idempotencyKeyHash) {
    public OutboxRedriveHistoryCursor {
        Objects.requireNonNull(redrivenAt); Objects.requireNonNull(eventId);
        if (idempotencyKeyHash == null || !idempotencyKeyHash.matches("[0-9a-f]{64}"))
            throw new IllegalArgumentException("idempotencyKeyHash must be a SHA-256 digest");
    }
}
