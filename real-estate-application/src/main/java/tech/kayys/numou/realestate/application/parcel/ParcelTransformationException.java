package tech.kayys.numou.realestate.application.parcel;

/** Base application failure for a parcel transformation. */
public class ParcelTransformationException extends RuntimeException {
    public ParcelTransformationException(String message) {
        super(message);
    }
}
