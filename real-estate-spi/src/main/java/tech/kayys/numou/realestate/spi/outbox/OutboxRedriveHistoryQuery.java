package tech.kayys.numou.realestate.spi.outbox;

import tech.kayys.numou.foundation.domain.tenant.TenantId;
import java.time.Instant;
import java.util.Objects;

/** Tenant-scoped, bounded immutable redrive-history query. */
public record OutboxRedriveHistoryQuery(TenantId tenantId, Instant redrivenFrom,
        Instant redrivenUntil, OutboxRedriveHistoryCursor cursor, int limit) {
    public OutboxRedriveHistoryQuery {
        Objects.requireNonNull(tenantId);
        if (redrivenFrom != null && redrivenUntil != null && redrivenFrom.isAfter(redrivenUntil))
            throw new IllegalArgumentException("redrivenFrom must not be after redrivenUntil");
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("limit must be between 1 and 100");
    }
}
