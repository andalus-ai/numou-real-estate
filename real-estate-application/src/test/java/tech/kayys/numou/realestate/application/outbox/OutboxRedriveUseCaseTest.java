package tech.kayys.numou.realestate.application.outbox;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.spi.outbox.OutboxOperatorAuthorizationPort;
import tech.kayys.numou.realestate.spi.outbox.OutboxOperatorStore;
import tech.kayys.numou.realestate.spi.outbox.OutboxRedriveReceipt;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class OutboxRedriveUseCaseTest {
    @Test
    void authorizationDenialPrecedesPersistence() {
        AtomicBoolean persisted = new AtomicBoolean();
        OutboxOperatorAuthorizationPort denied = (tenant, actor) -> {
            throw new SecurityException("denied");
        };
        OutboxOperatorStore store = request -> {
            persisted.set(true);
            throw new AssertionError("persistence must not be called");
        };
        var command = new OutboxRedriveCommand(TenantId.generate(), UUID.randomUUID(),
                "operator-1", "incident recovery", "a".repeat(64), Instant.parse("2099-01-01T00:00:00Z"));

        assertThrows(SecurityException.class, () -> new OutboxRedriveUseCase(denied, store).execute(command));
        assertFalse(persisted.get());
    }

    @Test
    void authorizedRequestIsPassedToAtomicStore() {
        AtomicBoolean authorized = new AtomicBoolean();
        AtomicBoolean persisted = new AtomicBoolean();
        var command = new OutboxRedriveCommand(TenantId.generate(), UUID.randomUUID(),
                "operator-1", "incident recovery", "b".repeat(64), Instant.parse("2099-01-01T00:00:00Z"));
        OutboxOperatorAuthorizationPort authorization = (tenant, actor) -> authorized.set(true);
        OutboxOperatorStore store = request -> {
            assertTrue(authorized.get());
            persisted.set(true);
            return new OutboxRedriveReceipt(request.eventId(), request.actorId(), request.reason(),
                    request.requestedAt(), false);
        };

        var result = new OutboxRedriveUseCase(authorization, store).execute(command);
        assertTrue(persisted.get());
        assertEquals(command.eventId(), result.eventId());
        assertFalse(result.replayed());
    }
}
