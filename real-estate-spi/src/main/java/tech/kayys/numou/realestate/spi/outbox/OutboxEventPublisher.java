package tech.kayys.numou.realestate.spi.outbox;

/** Broker/transport adapter. Implementations must use eventId as the downstream idempotency key. */
@FunctionalInterface
public interface OutboxEventPublisher {
    void publish(OutboxMessage message) throws Exception;
}
