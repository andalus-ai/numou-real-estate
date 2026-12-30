package tech.kayys.numou.realestate.spi.outbox;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Metadata-only immutable receipt; never contains the event payload. */
public record OutboxRedriveReceipt(UUID eventId, String actorId, String reason,
                                   Instant redrivenAt, boolean replayed) {
    public OutboxRedriveReceipt {
        Objects.requireNonNull(eventId, "eventId cannot be null");
        Objects.requireNonNull(actorId, "actorId cannot be null");
        Objects.requireNonNull(reason, "reason cannot be null");
        Objects.requireNonNull(redrivenAt, "redrivenAt cannot be null");
    }

    public OutboxRedriveReceipt asReplay() {
        return new OutboxRedriveReceipt(eventId, actorId, reason, redrivenAt, true);
    }
}
