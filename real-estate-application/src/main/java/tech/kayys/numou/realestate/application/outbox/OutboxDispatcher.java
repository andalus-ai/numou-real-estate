package tech.kayys.numou.realestate.application.outbox;

import tech.kayys.numou.realestate.spi.outbox.LeasedOutboxMessage;
import tech.kayys.numou.realestate.spi.outbox.OutboxEventPublisher;
import tech.kayys.numou.realestate.spi.outbox.OutboxEventStore;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/**
 * Synchronous bounded dispatcher. Delivery is at-least-once: publishers/consumers
 * must deduplicate by eventId because a process can fail after publish and before ack.
 */
public final class OutboxDispatcher {
    private final OutboxEventStore store;
    private final OutboxEventPublisher publisher;
    private final OutboxDispatchPolicy policy;
    private final Clock clock;

    public OutboxDispatcher(OutboxEventStore store, OutboxEventPublisher publisher, OutboxDispatchPolicy policy) {
        this(store, publisher, policy, Clock.systemUTC());
    }

    public OutboxDispatcher(OutboxEventStore store, OutboxEventPublisher publisher,
                            OutboxDispatchPolicy policy, Clock clock) {
        this.store = Objects.requireNonNull(store, "store cannot be null");
        this.publisher = Objects.requireNonNull(publisher, "publisher cannot be null");
        this.policy = Objects.requireNonNull(policy, "policy cannot be null");
        this.clock = Objects.requireNonNull(clock, "clock cannot be null");
    }

    public OutboxDispatchReport dispatch(String workerId, Instant now) {
        if (workerId == null || workerId.isBlank()) throw new IllegalArgumentException("workerId cannot be blank");
        Objects.requireNonNull(now, "now cannot be null");
        var claimed = store.claim(workerId, policy.batchSize(), now, policy.leaseDuration());
        int published = 0;
        int rescheduled = 0;
        int deadLettered = 0;
        for (LeasedOutboxMessage leased : claimed) {
            try {
                publisher.publish(leased.message());
            } catch (Exception failure) {
                Instant completedAt = clock.instant();
                boolean terminal = leased.message().attempt() >= policy.maxAttempts();
                Instant nextAttempt = completedAt.plus(policy.backoffForAttempt(leased.message().attempt()));
                store.reschedule(leased.message().eventId(), leased.leaseToken(), nextAttempt, completedAt,
                        safeError(failure), terminal);
                if (terminal) deadLettered++; else rescheduled++;
                continue;
            }
            // A failed acknowledgement must propagate. Republishing within this worker would
            // risk a duplicate; the lease will expire and another worker will retry safely.
            store.markPublished(leased.message().eventId(), leased.leaseToken(), clock.instant());
            published++;
        }
        return new OutboxDispatchReport(claimed.size(), published, rescheduled, deadLettered);
    }

    private static String safeError(Exception failure) {
        // Exception messages can contain credentials, broker addresses or payload fragments.
        // Persist only the exception type; detailed diagnostics belong in redacted host logs.
        String detail = failure.getClass().getSimpleName();
        return detail.length() <= 2000 ? detail : detail.substring(0, 2000);
    }
}
