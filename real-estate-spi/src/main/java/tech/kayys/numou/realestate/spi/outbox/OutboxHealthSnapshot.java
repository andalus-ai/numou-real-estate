package tech.kayys.numou.realestate.spi.outbox;

import java.time.Duration;
import java.util.Objects;

/**
 * Point-in-time operational view of the durable outbox.
 * Counts are aggregate-wide; this type intentionally exposes no event payloads or tenant data.
 */
public record OutboxHealthSnapshot(
        long pending,
        long ready,
        long leased,
        long expiredLeases,
        long deadLettered,
        long published,
        Duration oldestPendingAge,
        Duration oldestReadyAge) {

    public OutboxHealthSnapshot {
        if (pending < 0 || ready < 0 || leased < 0 || expiredLeases < 0
                || deadLettered < 0 || published < 0) {
            throw new IllegalArgumentException("outbox counts cannot be negative");
        }
        Objects.requireNonNull(oldestPendingAge, "oldestPendingAge cannot be null");
        Objects.requireNonNull(oldestReadyAge, "oldestReadyAge cannot be null");
        if (oldestPendingAge.isNegative() || oldestReadyAge.isNegative()) {
            throw new IllegalArgumentException("outbox ages cannot be negative");
        }
        if (ready > pending || leased > pending || expiredLeases > leased) {
            throw new IllegalArgumentException("outbox state counts are inconsistent");
        }
    }
}
