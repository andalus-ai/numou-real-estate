package tech.kayys.numou.realestate.spi.outbox;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable, transport-neutral representation of a committed outbox event. */
public record OutboxMessage(
        UUID eventId,
        UUID tenantId,
        String aggregateType,
        UUID aggregateId,
        String eventType,
        int schemaVersion,
        String payload,
        Instant occurredAt,
        int attempt
) {
    public OutboxMessage {
        Objects.requireNonNull(eventId, "eventId cannot be null");
        Objects.requireNonNull(tenantId, "tenantId cannot be null");
        aggregateType = required(aggregateType, "aggregateType");
        Objects.requireNonNull(aggregateId, "aggregateId cannot be null");
        eventType = required(eventType, "eventType");
        if (schemaVersion < 1) throw new IllegalArgumentException("schemaVersion must be positive");
        Objects.requireNonNull(payload, "payload cannot be null");
        Objects.requireNonNull(occurredAt, "occurredAt cannot be null");
        if (attempt < 1) throw new IllegalArgumentException("attempt must be positive");
    }

    private static String required(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " cannot be blank");
        return value;
    }
}
