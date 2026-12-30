package tech.kayys.numou.realestate.application.outbox;

import tech.kayys.numou.foundation.domain.tenant.TenantId;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Command built from trusted host security context; never bind tenant/actor from an HTTP body. */
public record OutboxRedriveCommand(TenantId tenantId, UUID eventId, String actorId,
                                   String reason, String idempotencyKeyHash, Instant requestedAt) {
    public OutboxRedriveCommand {
        Objects.requireNonNull(tenantId, "tenantId cannot be null");
        Objects.requireNonNull(eventId, "eventId cannot be null");
        Objects.requireNonNull(requestedAt, "requestedAt cannot be null");
        if (actorId == null || actorId.isBlank() || actorId.length() > 200) {
            throw new IllegalArgumentException("actorId must be nonblank and at most 200 characters");
        }
        if (reason == null || reason.isBlank() || reason.length() > 1000) {
            throw new IllegalArgumentException("reason must be nonblank and at most 1000 characters");
        }
        if (idempotencyKeyHash == null || !idempotencyKeyHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("idempotencyKeyHash must be a lowercase SHA-256 hex digest");
        }
    }
}
