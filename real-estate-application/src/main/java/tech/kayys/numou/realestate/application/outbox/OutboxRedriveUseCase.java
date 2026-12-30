package tech.kayys.numou.realestate.application.outbox;

import tech.kayys.numou.realestate.spi.outbox.OutboxOperatorAuthorizationPort;
import tech.kayys.numou.realestate.spi.outbox.OutboxOperatorStore;
import tech.kayys.numou.realestate.spi.outbox.OutboxRedriveReceipt;
import tech.kayys.numou.realestate.spi.outbox.OutboxRedriveRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/** Authorized, tenant-scoped and idempotent outbox recovery. */
public final class OutboxRedriveUseCase {
    private final OutboxOperatorAuthorizationPort authorization;
    private final OutboxOperatorStore store;

    public OutboxRedriveUseCase(OutboxOperatorAuthorizationPort authorization, OutboxOperatorStore store) {
        this.authorization = Objects.requireNonNull(authorization, "authorization cannot be null");
        this.store = Objects.requireNonNull(store, "store cannot be null");
    }

    public OutboxRedriveReceipt execute(OutboxRedriveCommand command) {
        Objects.requireNonNull(command, "command cannot be null");
        // Authorization precedes every persistence operation.
        authorization.authorizeRedrive(command.tenantId(), command.actorId().strip());
        String fingerprint = sha256(canonical(
                command.tenantId().toString(), command.eventId().toString(),
                command.actorId().strip(), command.reason().strip()));
        return store.redrive(new OutboxRedriveRequest(command.tenantId(), command.eventId(),
                command.actorId(), command.reason(), command.idempotencyKeyHash(), fingerprint,
                command.requestedAt()));
    }

    private static String canonical(String... values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            result.append(value.length()).append(':').append(value);
        }
        return result.toString();
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", impossible);
        }
    }
}
