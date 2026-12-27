package tech.kayys.numou.realestate.adapter.persistence.postgres;

/** A tenant-scoped parcel update did not match its expected persisted revision. */
public final class ParcelOptimisticLockException extends ParcelPersistenceException {
    public ParcelOptimisticLockException(String message) {
        super(message);
    }
}
