package tech.kayys.numou.realestate.adapter.persistence.postgres;

import tech.kayys.numou.foundation.domain.tenant.TenantId;

/**
 * Supplies the authenticated tenant for a tenant-bound database transaction.
 *
 * <p>The host must implement this from its trusted security/execution context,
 * never from a request DTO, message payload, or caller-controlled header.
 * Implementations may use a request-scoped or explicitly propagated worker
 * context. A missing context must return {@code null} only to fail closed; it
 * must never fall back to a default tenant.</p>
 */
@FunctionalInterface
public interface TrustedTenantContext {
    TenantId currentTenantId();
}
