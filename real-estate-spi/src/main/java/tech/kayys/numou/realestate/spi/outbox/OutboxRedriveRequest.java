package tech.kayys.numou.realestate.spi.outbox;

import tech.kayys.numou.foundation.domain.tenant.TenantId;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Trusted tenant/actor context plus a bounded, audited redrive request. */
public record OutboxRedriveRequest(
        TenantId tenantId,
        UUID eventId,
        String actorId,
        String reason,
        String idempotencyKeyHash,
        String requestFingerprint,
        Instant requestedAt) {
    public OutboxRedriveRequest {
        Objects.requireNonNull(tenantId, "tenantId cannot be null");
        Objects.requireNonNull(eventId, "eventId cannot be null");
        actorId = required(actorId, "actorId", 200);
        reason = required(reason, "reason", 1000);
        idempotencyKeyHash = hash(idempotencyKeyHash, "idempotencyKeyHash");
        requestFingerprint = hash(requestFingerprint, "requestFingerprint");
        Objects.requireNonNull(requestedAt, "requestedAt cannot be null");
    }

    private static String required(String value, String field, int max) {
        if (value == null || value.isBlank() || value.length() > max) {
            throw new IllegalArgumentException(field + " must be nonblank and at most " + max + " characters");
        }
        return value.strip();
    }

    private static String hash(String value, String field) {
        if (value == null || !value.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException(field + " must be a lowercase SHA-256 hex digest");
        }
        return value;
    }
}
