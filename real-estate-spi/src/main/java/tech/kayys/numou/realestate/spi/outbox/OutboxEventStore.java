package tech.kayys.numou.realestate.spi.outbox;

import java.time.Instant;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** Durable outbox operations. Implementations must fence all mutations by lease token. */
public interface OutboxEventStore {
    List<LeasedOutboxMessage> claim(String workerId, int limit, Instant now, Duration leaseDuration);

    void markPublished(UUID eventId, UUID leaseToken, Instant publishedAt);

    void reschedule(UUID eventId, UUID leaseToken, Instant availableAt, Instant failedAt, String error, boolean deadLetter);

    /** Requeues one dead-lettered event for an operator-authorized redrive. */
    void redrive(UUID eventId, Instant now);
}
