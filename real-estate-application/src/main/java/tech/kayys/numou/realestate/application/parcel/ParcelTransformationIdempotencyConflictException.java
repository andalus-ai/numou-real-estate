package tech.kayys.numou.realestate.application.parcel;

/** An idempotency key was already used for a different transformation request. */
public final class ParcelTransformationIdempotencyConflictException extends ParcelTransformationException {
    public ParcelTransformationIdempotencyConflictException() {
        super("idempotency key was already used for a different parcel transformation");
    }
}
