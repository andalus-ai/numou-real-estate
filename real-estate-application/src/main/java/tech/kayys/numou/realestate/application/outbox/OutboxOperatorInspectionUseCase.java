package tech.kayys.numou.realestate.application.outbox;

import tech.kayys.numou.realestate.spi.outbox.OutboxDeadLetterQuery;
import tech.kayys.numou.realestate.spi.outbox.OutboxDeadLetterSummary;
import tech.kayys.numou.realestate.spi.outbox.OutboxOperatorPage;
import tech.kayys.numou.realestate.spi.outbox.OutboxOperatorReadAuthorizationPort;
import tech.kayys.numou.realestate.spi.outbox.OutboxOperatorReadStore;
import tech.kayys.numou.realestate.spi.outbox.OutboxRedriveHistoryEntry;
import tech.kayys.numou.realestate.spi.outbox.OutboxRedriveHistoryQuery;
import tech.kayys.numou.foundation.domain.tenant.TenantId;

import java.util.Objects;

/** Authorization-first facade for bounded, tenant-scoped, metadata-only outbox inspection. */
public final class OutboxOperatorInspectionUseCase {
    private final OutboxOperatorReadAuthorizationPort authorization;
    private final OutboxOperatorReadStore store;

    public OutboxOperatorInspectionUseCase(OutboxOperatorReadAuthorizationPort authorization,
                                           OutboxOperatorReadStore store) {
        this.authorization = Objects.requireNonNull(authorization);
        this.store = Objects.requireNonNull(store);
    }

    public OutboxOperatorPage<OutboxDeadLetterSummary, tech.kayys.numou.realestate.spi.outbox.OutboxDeadLetterCursor>
    findDeadLetters(TenantId tenantId, String actorId, OutboxDeadLetterQuery query) {
        authorize(tenantId, actorId);
        requireTenant(tenantId, query.tenantId());
        return store.findDeadLetters(query);
    }

    public OutboxOperatorPage<OutboxRedriveHistoryEntry, tech.kayys.numou.realestate.spi.outbox.OutboxRedriveHistoryCursor>
    findRedriveHistory(TenantId tenantId, String actorId, OutboxRedriveHistoryQuery query) {
        authorize(tenantId, actorId);
        requireTenant(tenantId, query.tenantId());
        return store.findRedriveHistory(query);
    }

    private void authorize(TenantId tenantId, String actorId) {
        Objects.requireNonNull(tenantId, "tenantId cannot be null");
        if (actorId == null || actorId.isBlank()) throw new IllegalArgumentException("actorId cannot be blank");
        authorization.authorizeInspection(tenantId, actorId.strip());
    }

    private static void requireTenant(TenantId trustedTenant, TenantId queryTenant) {
        if (!trustedTenant.equals(queryTenant)) throw new SecurityException("operator query tenant does not match trusted tenant context");
    }
}
