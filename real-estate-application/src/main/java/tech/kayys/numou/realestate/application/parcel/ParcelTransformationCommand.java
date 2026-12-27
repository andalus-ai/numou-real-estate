package tech.kayys.numou.realestate.application.parcel;

import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.domain.identifier.LandParcelId;
import tech.kayys.numou.realestate.domain.identifier.ParcelLineageId;
import tech.kayys.numou.realestate.domain.parcel.ParcelLineageType;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Application request data for a parcel transformation.
 *
 * <p>{@code tenantId} must be injected from the authenticated tenant context by the
 * application boundary; it must never be trusted from an unverified request-body field.</p>
 */
public record ParcelTransformationCommand(
        TenantId tenantId,
        ParcelLineageId lineageId,
        ParcelLineageType type,
        List<LandParcelId> sourceParcelIds,
        List<LandParcelId> successorParcelIds,
        Map<LandParcelId, Long> expectedSourceRevisions,
        String idempotencyKey,
        Instant effectiveAt,
        Instant recordedAt,
        Optional<String> authorityReference
) {
    public ParcelTransformationCommand {
        Objects.requireNonNull(tenantId, "tenantId cannot be null");
        Objects.requireNonNull(lineageId, "lineageId cannot be null");
        Objects.requireNonNull(type, "type cannot be null");
        sourceParcelIds = List.copyOf(Objects.requireNonNull(sourceParcelIds, "sourceParcelIds cannot be null"));
        successorParcelIds = List.copyOf(Objects.requireNonNull(successorParcelIds, "successorParcelIds cannot be null"));
        expectedSourceRevisions = Map.copyOf(Objects.requireNonNull(expectedSourceRevisions, "expectedSourceRevisions cannot be null"));
        Objects.requireNonNull(idempotencyKey, "idempotencyKey cannot be null");
        Objects.requireNonNull(effectiveAt, "effectiveAt cannot be null");
        Objects.requireNonNull(recordedAt, "recordedAt cannot be null");
        Objects.requireNonNull(authorityReference, "authorityReference cannot be null");
        if (idempotencyKey.isBlank() || idempotencyKey.length() > 200) {
            throw new IllegalArgumentException("idempotencyKey must contain 1..200 characters");
        }
        if (new HashSet<>(sourceParcelIds).size() != sourceParcelIds.size()
                || new HashSet<>(successorParcelIds).size() != successorParcelIds.size()) {
            throw new IllegalArgumentException("parcel identifiers must be unique");
        }
        if (!expectedSourceRevisions.keySet().equals(new HashSet<>(sourceParcelIds))) {
            throw new IllegalArgumentException("expected revisions must be supplied for every source and no other parcel");
        }
        if (expectedSourceRevisions.values().stream().anyMatch(value -> value == null || value < 1)) {
            throw new IllegalArgumentException("expected source revisions must be positive");
        }
    }
}
