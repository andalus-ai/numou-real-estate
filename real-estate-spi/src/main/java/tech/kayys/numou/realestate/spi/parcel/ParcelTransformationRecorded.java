package tech.kayys.numou.realestate.spi.parcel;

import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.domain.identifier.LandParcelId;
import tech.kayys.numou.realestate.domain.identifier.ParcelLineageId;
import tech.kayys.numou.realestate.domain.parcel.ParcelLineageType;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Versioned, provider-neutral outbox payload for a completed parcel transformation. */
public record ParcelTransformationRecorded(
        int schemaVersion,
        TenantId tenantId,
        ParcelLineageId lineageId,
        ParcelLineageType type,
        List<LandParcelId> sourceParcelIds,
        List<LandParcelId> successorParcelIds,
        Instant effectiveAt,
        Instant recordedAt
) {
    public ParcelTransformationRecorded {
        if (schemaVersion != 1) {
            throw new IllegalArgumentException("unsupported event schema version");
        }
        Objects.requireNonNull(tenantId, "tenantId cannot be null");
        Objects.requireNonNull(lineageId, "lineageId cannot be null");
        Objects.requireNonNull(type, "type cannot be null");
        sourceParcelIds = List.copyOf(Objects.requireNonNull(sourceParcelIds, "sourceParcelIds cannot be null"));
        successorParcelIds = List.copyOf(Objects.requireNonNull(successorParcelIds, "successorParcelIds cannot be null"));
        Objects.requireNonNull(effectiveAt, "effectiveAt cannot be null");
        Objects.requireNonNull(recordedAt, "recordedAt cannot be null");
    }

    public static ParcelTransformationRecorded from(
            tech.kayys.numou.realestate.domain.parcel.ParcelLineage lineage
    ) {
        return new ParcelTransformationRecorded(1, lineage.tenantId(), lineage.id(), lineage.type(),
                lineage.sourceParcelIds(), lineage.successorParcelIds(),
                lineage.effectiveAt(), lineage.recordedAt());
    }
}
