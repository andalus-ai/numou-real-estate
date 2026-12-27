package tech.kayys.numou.realestate.domain.parcel;

import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.domain.identifier.LandParcelId;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Tenant-scoped parcel record and its operational lifecycle.
 *
 * <p>The aggregate deliberately does not contain cadastral geometry, legal
 * title conclusions, party identity, document contents, or generic Asset
 * lifecycle. Those concerns have separate owners and contracts.</p>
 */
public record LandParcel(
        TenantId tenantId,
        LandParcelId id,
        ParcelStatus status,
        long revision,
        Optional<ExternalParcelReference> externalReference,
        Instant createdAt,
        Instant updatedAt
) {

    public LandParcel {
        Objects.requireNonNull(tenantId, "tenantId cannot be null");
        Objects.requireNonNull(id, "id cannot be null");
        Objects.requireNonNull(status, "status cannot be null");
        Objects.requireNonNull(externalReference, "externalReference cannot be null");
        Objects.requireNonNull(createdAt, "createdAt cannot be null");
        Objects.requireNonNull(updatedAt, "updatedAt cannot be null");

        if (revision < 1) {
            throw new IllegalArgumentException("revision must be at least 1");
        }
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("updatedAt cannot be before createdAt");
        }
    }

    public static LandParcel record(
            TenantId tenantId,
            LandParcelId id,
            Instant recordedAt
    ) {
        Objects.requireNonNull(recordedAt, "recordedAt cannot be null");
        return new LandParcel(
                tenantId,
                id,
                ParcelStatus.RECORDED,
                1,
                Optional.empty(),
                recordedAt,
                recordedAt
        );
    }

    /**
     * Replaces the asserted external reference without implying verification.
     * A retired parcel is immutable through this lifecycle API.
     */
    public LandParcel assignExternalReference(
            ExternalParcelReference reference,
            Instant occurredAt
    ) {
        Objects.requireNonNull(reference, "reference cannot be null");
        requireMutable(occurredAt);
        if (reference.equals(externalReference.orElse(null))) {
            return this;
        }
        return new LandParcel(
                tenantId, id, status, nextRevision(), Optional.of(reference), createdAt, occurredAt
        );
    }

    public LandParcel activate(Instant occurredAt) {
        requireMutable(occurredAt);
        if (status != ParcelStatus.RECORDED) {
            throw new IllegalStateException("only a recorded parcel can be activated");
        }
        return new LandParcel(
                tenantId, id, ParcelStatus.ACTIVE, nextRevision(), externalReference, createdAt, occurredAt
        );
    }

    /**
     * Marks an active parcel as replaced by an explicitly recorded lineage operation.
     * This is distinct from retirement, which is an independent operational decision.
     */
    public LandParcel supersede(Instant occurredAt) {
        requireMutable(occurredAt);
        if (status != ParcelStatus.ACTIVE) {
            throw new IllegalStateException("only an active parcel can be superseded");
        }
        return new LandParcel(
                tenantId, id, ParcelStatus.SUPERSEDED, nextRevision(), externalReference, createdAt, occurredAt
        );
    }

    public LandParcel retire(Instant occurredAt) {
        requireMutable(occurredAt);
        if (status != ParcelStatus.ACTIVE) {
            throw new IllegalStateException("only an active parcel can be retired");
        }
        return new LandParcel(
                tenantId, id, ParcelStatus.RETIRED, nextRevision(), externalReference, createdAt, occurredAt
        );
    }

    private void requireMutable(Instant occurredAt) {
        Objects.requireNonNull(occurredAt, "occurredAt cannot be null");
        if (status == ParcelStatus.RETIRED || status == ParcelStatus.SUPERSEDED) {
            throw new IllegalStateException("retired or superseded parcel cannot be changed");
        }
        if (occurredAt.isBefore(updatedAt)) {
            throw new IllegalArgumentException("occurredAt cannot be before updatedAt");
        }
    }

    private long nextRevision() {
        return Math.addExact(revision, 1);
    }
}
