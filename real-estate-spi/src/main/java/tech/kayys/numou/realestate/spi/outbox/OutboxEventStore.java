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

    /**
     * Legacy low-level recovery hook retained for source compatibility.
     * Host APIs must use OutboxRedriveUseCase so authorization and atomic audit evidence are enforced.
     */
    @Deprecated(forRemoval = false)
    void redrive(UUID eventId, Instant now);
}
