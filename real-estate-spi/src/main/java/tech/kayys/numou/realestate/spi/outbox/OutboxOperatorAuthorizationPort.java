package tech.kayys.numou.realestate.spi.outbox;

import tech.kayys.numou.foundation.domain.tenant.TenantId;

/** Host adapter validates actor identity and tenant-scoped outbox-redrive permission. */
@FunctionalInterface
public interface OutboxOperatorAuthorizationPort {
    void authorizeRedrive(TenantId tenantId, String actorId);
}
