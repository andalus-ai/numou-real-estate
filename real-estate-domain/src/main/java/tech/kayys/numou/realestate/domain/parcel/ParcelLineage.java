package tech.kayys.numou.realestate.domain.parcel;

import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.domain.identifier.LandParcelId;
import tech.kayys.numou.realestate.domain.identifier.ParcelLineageId;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable record of an explicitly asserted parcel transformation.
 *
 * <p>Subdivision has one source and at least two successors. Amalgamation has
 * at least two sources and one successor. This record does not mutate parcel
 * aggregates, prove legal approval, or establish geometric correctness.</p>
 */
public record ParcelLineage(
        TenantId tenantId,
        ParcelLineageId id,
        ParcelLineageType type,
        List<LandParcelId> sourceParcelIds,
        List<LandParcelId> successorParcelIds,
        Instant effectiveAt,
        Instant recordedAt,
        Optional<String> authorityReference
) {
    public ParcelLineage {
        Objects.requireNonNull(tenantId, "tenantId cannot be null");
        Objects.requireNonNull(id, "id cannot be null");
        Objects.requireNonNull(type, "type cannot be null");
        Objects.requireNonNull(sourceParcelIds, "sourceParcelIds cannot be null");
        Objects.requireNonNull(successorParcelIds, "successorParcelIds cannot be null");
        Objects.requireNonNull(effectiveAt, "effectiveAt cannot be null");
        Objects.requireNonNull(recordedAt, "recordedAt cannot be null");
        Objects.requireNonNull(authorityReference, "authorityReference cannot be null");

        sourceParcelIds = List.copyOf(sourceParcelIds);
        successorParcelIds = List.copyOf(successorParcelIds);
        authorityReference = authorityReference.map(value -> {
            String normalized = value.trim();
            if (normalized.isEmpty()) {
                throw new IllegalArgumentException("authorityReference cannot be blank");
            }
            return normalized;
        });

        if (recordedAt.isBefore(effectiveAt)) {
            throw new IllegalArgumentException("recordedAt cannot be before effectiveAt");
        }
        if (sourceParcelIds.stream().anyMatch(Objects::isNull)
                || successorParcelIds.stream().anyMatch(Objects::isNull)) {
            throw new NullPointerException("parcel identifiers cannot contain null");
        }
        if (new HashSet<>(sourceParcelIds).size() != sourceParcelIds.size()) {
            throw new IllegalArgumentException("source parcel identifiers must be unique");
        }
        if (new HashSet<>(successorParcelIds).size() != successorParcelIds.size()) {
            throw new IllegalArgumentException("successor parcel identifiers must be unique");
        }
        var overlap = new HashSet<>(sourceParcelIds);
        overlap.retainAll(successorParcelIds);
        if (!overlap.isEmpty()) {
            throw new IllegalArgumentException("a parcel cannot be both source and successor in one operation");
        }

        switch (type) {
            case SUBDIVISION -> {
                if (sourceParcelIds.size() != 1 || successorParcelIds.size() < 2) {
                    throw new IllegalArgumentException(
                            "subdivision requires exactly one source and at least two successors");
                }
            }
            case AMALGAMATION -> {
                if (sourceParcelIds.size() < 2 || successorParcelIds.size() != 1) {
                    throw new IllegalArgumentException(
                            "amalgamation requires at least two sources and exactly one successor");
                }
            }
        }
    }

    public static ParcelLineage subdivision(
            TenantId tenantId,
            ParcelLineageId id,
            LandParcelId source,
            List<LandParcelId> successors,
            Instant effectiveAt,
            Instant recordedAt,
            Optional<String> authorityReference
    ) {
        return new ParcelLineage(tenantId, id, ParcelLineageType.SUBDIVISION,
                List.of(Objects.requireNonNull(source, "source cannot be null")),
                successors, effectiveAt, recordedAt, authorityReference);
    }

    public static ParcelLineage amalgamation(
            TenantId tenantId,
            ParcelLineageId id,
            List<LandParcelId> sources,
            LandParcelId successor,
            Instant effectiveAt,
            Instant recordedAt,
            Optional<String> authorityReference
    ) {
        return new ParcelLineage(tenantId, id, ParcelLineageType.AMALGAMATION,
                sources, List.of(Objects.requireNonNull(successor, "successor cannot be null")),
                effectiveAt, recordedAt, authorityReference);
    }
}
