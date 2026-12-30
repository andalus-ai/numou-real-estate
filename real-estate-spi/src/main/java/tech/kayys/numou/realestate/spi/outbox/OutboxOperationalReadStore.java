package tech.kayys.numou.realestate.spi.outbox;

import java.time.Instant;

/** Read-only operational queries for host health endpoints and metrics exporters. */
public interface OutboxOperationalReadStore {
    /** Returns an aggregate-wide snapshot evaluated against the supplied instant. */
    OutboxHealthSnapshot snapshot(Instant asOf);
}
