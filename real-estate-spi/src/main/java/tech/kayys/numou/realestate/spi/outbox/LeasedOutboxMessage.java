package tech.kayys.numou.realestate.spi.outbox;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** A claimed event; the lease token fences stale workers from acknowledging it. */
public record LeasedOutboxMessage(OutboxMessage message, UUID leaseToken, Instant leaseUntil) {
    public LeasedOutboxMessage {
        Objects.requireNonNull(message, "message cannot be null");
        Objects.requireNonNull(leaseToken, "leaseToken cannot be null");
        Objects.requireNonNull(leaseUntil, "leaseUntil cannot be null");
    }
}
