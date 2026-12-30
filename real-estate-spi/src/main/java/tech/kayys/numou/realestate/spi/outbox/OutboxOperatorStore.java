package tech.kayys.numou.realestate.spi.outbox;

/**
 * Atomic operator recovery boundary. Implementations must tenant-scope the target event
 * and commit the redrive state change and immutable audit receipt in one transaction.
 */
@FunctionalInterface
public interface OutboxOperatorStore {
    OutboxRedriveReceipt redrive(OutboxRedriveRequest request);
}
