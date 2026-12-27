package tech.kayys.numou.realestate.application.outbox;

import java.time.Duration;
import java.util.Objects;

public record OutboxDispatchPolicy(int batchSize, int maxAttempts, Duration leaseDuration,
                                   Duration initialBackoff, Duration maxBackoff) {
    public OutboxDispatchPolicy {
        if (batchSize < 1 || maxAttempts < 1) throw new IllegalArgumentException("batchSize and maxAttempts must be positive");
        Objects.requireNonNull(leaseDuration, "leaseDuration cannot be null");
        Objects.requireNonNull(initialBackoff, "initialBackoff cannot be null");
        Objects.requireNonNull(maxBackoff, "maxBackoff cannot be null");
        if (leaseDuration.isZero() || leaseDuration.isNegative()
                || initialBackoff.isNegative() || maxBackoff.isNegative()
                || maxBackoff.compareTo(initialBackoff) < 0) {
            throw new IllegalArgumentException("invalid lease/backoff durations");
        }
    }

    public Duration backoffForAttempt(int attempt) {
        if (attempt < 1) throw new IllegalArgumentException("attempt must be positive");
        Duration delay = initialBackoff;
        for (int i = 1; i < attempt && delay.compareTo(maxBackoff) < 0; i++) {
            try {
                delay = delay.multipliedBy(2);
            } catch (ArithmeticException overflow) {
                return maxBackoff;
            }
        }
        return delay.compareTo(maxBackoff) > 0 ? maxBackoff : delay;
    }
}
