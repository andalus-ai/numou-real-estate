package tech.kayys.numou.realestate.domain.identifier;

import tech.kayys.numou.foundation.domain.identifier.DomainId;

import java.util.Objects;
import java.util.UUID;

/** Stable internal identity of a building, independent of external registry identifiers. */
public record BuildingId(UUID value) implements DomainId<UUID> {
    public BuildingId {
        Objects.requireNonNull(value, "BuildingId value cannot be null");
    }

    public static BuildingId generate() {
        return new BuildingId(UUID.randomUUID());
    }

    public static BuildingId of(UUID value) {
        return new BuildingId(value);
    }

    public static BuildingId fromString(String value) {
        return new BuildingId(UUID.fromString(value));
    }
}
