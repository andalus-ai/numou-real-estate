package tech.kayys.numou.realestate.spi.outbox;

import tech.kayys.numou.foundation.domain.tenant.TenantId;

/** Host-owned permission check for tenant-scoped operator inspection. */
@FunctionalInterface
public interface OutboxOperatorReadAuthorizationPort {
    void authorizeInspection(TenantId tenantId, String actorId);
}
