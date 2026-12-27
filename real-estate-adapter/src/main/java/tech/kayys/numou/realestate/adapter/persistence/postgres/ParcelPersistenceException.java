package tech.kayys.numou.realestate.adapter.persistence.postgres;

/** Unchecked adapter failure; SQL details remain internal to the persistence boundary. */
public class ParcelPersistenceException extends RuntimeException {
    public ParcelPersistenceException(String message) {
        super(message);
    }

    public ParcelPersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
