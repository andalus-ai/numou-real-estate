package tech.kayys.numou.realestate.domain.identifier;

import tech.kayys.numou.foundation.domain.identifier.DomainId;

import java.util.Objects;
import java.util.UUID;

/** Stable internal identity of a separately identifiable property unit. */
public record PropertyUnitId(UUID value) implements DomainId<UUID> {
    public PropertyUnitId {
        Objects.requireNonNull(value, "PropertyUnitId value cannot be null");
    }

    public static PropertyUnitId generate() {
        return new PropertyUnitId(UUID.randomUUID());
    }

    public static PropertyUnitId of(UUID value) {
        return new PropertyUnitId(value);
    }

    public static PropertyUnitId fromString(String value) {
        return new PropertyUnitId(UUID.fromString(value));
    }
}
