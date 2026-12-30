package tech.kayys.numou.realestate.spi.outbox;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Metadata-only immutable audit entry; excludes payload and idempotency secret. */
public record OutboxRedriveHistoryEntry(UUID eventId, String actorId, String reason,
        Instant redrivenAt, String idempotencyKeyHash) {
    public OutboxRedriveHistoryEntry {
        Objects.requireNonNull(eventId); Objects.requireNonNull(actorId);
        Objects.requireNonNull(reason); Objects.requireNonNull(redrivenAt);
        if (idempotencyKeyHash == null || !idempotencyKeyHash.matches("[0-9a-f]{64}"))
            throw new IllegalArgumentException("idempotencyKeyHash must be a SHA-256 digest");
    }
}
