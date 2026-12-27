package tech.kayys.numou.realestate.spi.parcel;

import tech.kayys.numou.realestate.domain.parcel.ParcelLineage;

import java.util.Objects;

/** Idempotency receipt persisted alongside its immutable lineage operation. */
public record StoredParcelTransformation(String requestFingerprint, ParcelLineage lineage) {
    public StoredParcelTransformation {
        Objects.requireNonNull(requestFingerprint, "requestFingerprint cannot be null");
        Objects.requireNonNull(lineage, "lineage cannot be null");
        if (requestFingerprint.isBlank()) {
            throw new IllegalArgumentException("requestFingerprint cannot be blank");
        }
    }
}
