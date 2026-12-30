package tech.kayys.numou.realestate.spi.outbox;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Opaque-to-clients keyset position for deterministic dead-letter pagination. */
public record OutboxDeadLetterCursor(Instant occurredAt, UUID eventId) {
    public OutboxDeadLetterCursor {
        Objects.requireNonNull(occurredAt, "occurredAt cannot be null");
        Objects.requireNonNull(eventId, "eventId cannot be null");
    }
}
