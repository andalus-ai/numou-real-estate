package tech.kayys.numou.realestate.spi.outbox;

import tech.kayys.numou.foundation.domain.tenant.TenantId;
import java.time.Instant;
import java.util.Objects;

/** Tenant-scoped bounded dead-letter query. */
public record OutboxDeadLetterQuery(TenantId tenantId, String eventType,
        Instant occurredFrom, Instant occurredUntil, OutboxDeadLetterCursor cursor, int limit) {
    public OutboxDeadLetterQuery {
        Objects.requireNonNull(tenantId, "tenantId cannot be null");
        if (eventType != null && eventType.isBlank()) eventType = null;
        if (occurredFrom != null && occurredUntil != null && occurredFrom.isAfter(occurredUntil))
            throw new IllegalArgumentException("occurredFrom must not be after occurredUntil");
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("limit must be between 1 and 100");
    }
}
