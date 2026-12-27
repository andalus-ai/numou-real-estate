package tech.kayys.numou.realestate.domain.identifier;

import tech.kayys.numou.foundation.domain.identifier.DomainId;

import java.util.Objects;
import java.util.UUID;

/** Stable internal identity of a land parcel, independent of jurisdictional cadastral identifiers. */
public record LandParcelId(UUID value) implements DomainId<UUID> {
    public LandParcelId {
        Objects.requireNonNull(value, "LandParcelId value cannot be null");
    }

    public static LandParcelId generate() {
        return new LandParcelId(UUID.randomUUID());
    }

    public static LandParcelId of(UUID value) {
        return new LandParcelId(value);
    }

    public static LandParcelId fromString(String value) {
        return new LandParcelId(UUID.fromString(value));
    }
}
