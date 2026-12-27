package tech.kayys.numou.realestate.spi.parcel;

import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.domain.identifier.LandParcelId;
import tech.kayys.numou.realestate.domain.parcel.LandParcel;
import tech.kayys.numou.realestate.domain.parcel.ParcelLineage;

import java.util.Optional;
import java.util.function.Function;

/**
 * Atomic persistence boundary for parcel transformations.
 *
 * <p>Implementations must execute the callback in one transaction, enforce tenant-scoped
 * reads, compare-and-set parcel revisions, and serialize concurrent requests for the same
 * tenant/idempotency key (for example, with a transaction-scoped key lock or unique reservation).
 * They must persist lineage and append the outbox event atomically. A thrown exception must
 * roll back all writes. Unique-key races must not permit partial parcel writes.</p>
 */
public interface ParcelTransformationUnitOfWork {
    <T> T execute(Function<Transaction, T> work);

    interface Transaction {
        Optional<LandParcel> findParcel(TenantId tenantId, LandParcelId parcelId);

        Optional<StoredParcelTransformation> findByIdempotencyKey(TenantId tenantId, String idempotencyKey);

        /** Insert a new parcel; fail if the tenant-scoped identity already exists. */
        void insertParcel(LandParcel parcel);

        /** Update an existing parcel only when its persisted revision equals expectedRevision. */
        void updateParcel(LandParcel parcel, long expectedRevision);

        /** Insert immutable lineage and reserve the tenant-scoped idempotency key. */
        void insertLineage(ParcelLineage lineage, String idempotencyKey, String requestFingerprint);

        /** Append the event to the transactional outbox in this same transaction. */
        void appendOutboxEvent(ParcelTransformationRecorded event);
    }
}
