package tech.kayys.numou.realestate.spi.outbox;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Safe operator projection. Deliberately excludes payload and raw last-error text. */
public record OutboxDeadLetterSummary(UUID eventId, String aggregateType, UUID aggregateId,
        String eventType, int schemaVersion, Instant occurredAt, int attempts, Instant deadLetteredAt) {
    public OutboxDeadLetterSummary {
        Objects.requireNonNull(eventId); Objects.requireNonNull(aggregateType);
        Objects.requireNonNull(aggregateId); Objects.requireNonNull(eventType);
        Objects.requireNonNull(occurredAt); Objects.requireNonNull(deadLetteredAt);
        if (schemaVersion < 1 || attempts < 1) throw new IllegalArgumentException("invalid event metadata");
    }
}
