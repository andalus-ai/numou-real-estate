package tech.kayys.numou.realestate.domain.identifier;

import tech.kayys.numou.foundation.domain.identifier.DomainId;

import java.util.Objects;
import java.util.UUID;

/** Stable identity of an explicit parcel lineage operation. */
public record ParcelLineageId(UUID value) implements DomainId<UUID> {
    public ParcelLineageId {
        Objects.requireNonNull(value, "ParcelLineageId value cannot be null");
    }

    public static ParcelLineageId generate() {
        return new ParcelLineageId(UUID.randomUUID());
    }

    public static ParcelLineageId of(UUID value) {
        return new ParcelLineageId(value);
    }

    public static ParcelLineageId fromString(String value) {
        return new ParcelLineageId(UUID.fromString(value));
    }
}
