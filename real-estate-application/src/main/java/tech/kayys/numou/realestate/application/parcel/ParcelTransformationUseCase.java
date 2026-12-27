package tech.kayys.numou.realestate.application.parcel;

import tech.kayys.numou.realestate.domain.parcel.LandParcel;
import tech.kayys.numou.realestate.domain.parcel.ParcelLineage;
import tech.kayys.numou.realestate.spi.parcel.ParcelTransformationRecorded;
import tech.kayys.numou.realestate.spi.parcel.ParcelTransformationUnitOfWork;
import tech.kayys.numou.realestate.spi.parcel.StoredParcelTransformation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Executes subdivision/amalgamation with tenant-scoped validation, optimistic concurrency,
 * idempotency, immutable lineage, and an atomic outbox write.
 */
public final class ParcelTransformationUseCase {
    private final ParcelTransformationUnitOfWork unitOfWork;

    public ParcelTransformationUseCase(ParcelTransformationUnitOfWork unitOfWork) {
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork cannot be null");
    }

    public ParcelLineage execute(ParcelTransformationCommand command) {
        Objects.requireNonNull(command, "command cannot be null");
        ParcelLineage requested = new ParcelLineage(
                command.tenantId(), command.lineageId(), command.type(),
                command.sourceParcelIds(), command.successorParcelIds(),
                command.effectiveAt(), command.recordedAt(), command.authorityReference());
        String fingerprint = fingerprint(command);

        return unitOfWork.execute(tx -> {
            var prior = tx.findByIdempotencyKey(command.tenantId(), command.idempotencyKey());
            if (prior.isPresent()) {
                StoredParcelTransformation stored = prior.get();
                if (!stored.requestFingerprint().equals(fingerprint)) {
                    throw new ParcelTransformationIdempotencyConflictException();
                }
                return stored.lineage();
            }

            for (var sourceId : command.sourceParcelIds()) {
                LandParcel source = tx.findParcel(command.tenantId(), sourceId)
                        .orElseThrow(() -> new ParcelTransformationException("source parcel not found in tenant scope"));
                long expectedRevision = command.expectedSourceRevisions().get(sourceId);
                if (source.revision() != expectedRevision) {
                    throw new ParcelTransformationException("source parcel revision conflict");
                }
                if (source.status() != tech.kayys.numou.realestate.domain.parcel.ParcelStatus.ACTIVE) {
                    throw new ParcelTransformationException("all source parcels must be active");
                }
            }

            for (var successorId : command.successorParcelIds()) {
                if (tx.findParcel(command.tenantId(), successorId).isPresent()) {
                    throw new ParcelTransformationException("successor parcel identity already exists in tenant scope");
                }
            }

            for (var sourceId : command.sourceParcelIds()) {
                LandParcel source = tx.findParcel(command.tenantId(), sourceId).orElseThrow();
                tx.updateParcel(source.supersede(command.recordedAt()), source.revision());
            }
            for (var successorId : command.successorParcelIds()) {
                LandParcel successor = LandParcel.record(command.tenantId(), successorId, command.recordedAt())
                        .activate(command.recordedAt());
                tx.insertParcel(successor);
            }

            tx.insertLineage(requested, command.idempotencyKey(), fingerprint);
            tx.appendOutboxEvent(ParcelTransformationRecorded.from(requested));
            return requested;
        });
    }

    private static String fingerprint(ParcelTransformationCommand command) {
        String canonical = String.join("|",
                command.tenantId().toString(),
                command.lineageId().toString(),
                command.type().name(),
                command.sourceParcelIds().stream().map(Object::toString).reduce((a, b) -> a + "," + b).orElse(""),
                command.successorParcelIds().stream().map(Object::toString).reduce((a, b) -> a + "," + b).orElse(""),
                command.expectedSourceRevisions().entrySet().stream()
                        .sorted(java.util.Map.Entry.comparingByKey(java.util.Comparator.comparing(Object::toString)))
                        .map(entry -> entry.getKey() + "=" + entry.getValue())
                        .reduce((a, b) -> a + "," + b).orElse(""),
                command.effectiveAt().toString(),
                command.recordedAt().toString(),
                command.authorityReference().orElse(""));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", impossible);
        }
    }
}
