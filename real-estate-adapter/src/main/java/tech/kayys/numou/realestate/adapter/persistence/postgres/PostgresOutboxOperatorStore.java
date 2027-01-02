package tech.kayys.numou.realestate.adapter.persistence.postgres;

import tech.kayys.numou.realestate.spi.outbox.OutboxOperatorStore;
import tech.kayys.numou.realestate.spi.outbox.OutboxRedriveReceipt;
import tech.kayys.numou.realestate.spi.outbox.OutboxRedriveRequest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Objects;

/**
 * PostgreSQL operator store. Requeue and immutable audit insertion share one transaction.
 * All event mutations and receipt lookups are tenant-scoped; payloads are never returned.
 */
public final class PostgresOutboxOperatorStore implements OutboxOperatorStore {
    private final DataSource dataSource;
    private final TrustedTenantContext tenantContext;

    public PostgresOutboxOperatorStore(DataSource dataSource, TrustedTenantContext tenantContext) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource cannot be null");
        this.tenantContext = Objects.requireNonNull(tenantContext, "tenantContext cannot be null");
    }

    @Override
    public OutboxRedriveReceipt redrive(OutboxRedriveRequest request) {
        Objects.requireNonNull(request, "request cannot be null");
        var trustedTenant = Objects.requireNonNull(tenantContext.currentTenantId(), "trusted tenant context is required");
        if (!trustedTenant.equals(request.tenantId())) {
            throw new SecurityException("outbox redrive tenant does not match authenticated database context");
        }
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement context = connection.prepareStatement("SELECT set_config('app.tenant_id', ?, true)")) {
                    context.setString(1, trustedTenant.value().toString());
                    context.execute();
                }
                lockIdempotencyKey(connection, request);
                var prior = findReceipt(connection, request);
                if (prior != null) {
                    connection.commit();
                    return prior.asReplay();
                }

                String update = """
                        UPDATE real_estate_outbox_event
                        SET attempts = 0, available_at = ?, dead_lettered_at = NULL, last_error = NULL,
                            lease_owner = NULL, lease_until = NULL, lease_token = NULL
                        WHERE tenant_id = ? AND event_id = ? AND published_at IS NULL
                          AND dead_lettered_at IS NOT NULL
                        """;
                try (PreparedStatement statement = connection.prepareStatement(update)) {
                    statement.setTimestamp(1, Timestamp.from(request.requestedAt()));
                    statement.setObject(2, request.tenantId().value());
                    statement.setObject(3, request.eventId());
                    if (statement.executeUpdate() != 1) {
                        throw new ParcelPersistenceException(
                                "outbox event is not dead-lettered or is outside the tenant scope");
                    }
                }

                String audit = """
                        INSERT INTO real_estate_outbox_redrive_audit
                            (tenant_id, idempotency_key_hash, request_fingerprint, event_id,
                             actor_id, reason, redriven_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """;
                try (PreparedStatement statement = connection.prepareStatement(audit)) {
                    statement.setObject(1, request.tenantId().value());
                    statement.setString(2, request.idempotencyKeyHash());
                    statement.setString(3, request.requestFingerprint());
                    statement.setObject(4, request.eventId());
                    statement.setString(5, request.actorId());
                    statement.setString(6, request.reason());
                    statement.setTimestamp(7, Timestamp.from(request.requestedAt()));
                    statement.executeUpdate();
                }

                connection.commit();
                return new OutboxRedriveReceipt(request.eventId(), request.actorId(),
                        request.reason(), request.requestedAt(), false);
            } catch (RuntimeException | SQLException | Error failure) {
                rollback(connection, failure);
                if (failure instanceof RuntimeException runtime) throw runtime;
                if (failure instanceof Error error) throw error;
                throw new ParcelPersistenceException("Could not commit audited outbox redrive", failure);
            } finally {
                try { connection.setAutoCommit(previousAutoCommit); } catch (SQLException ignored) { }
            }
        } catch (SQLException failure) {
            throw new ParcelPersistenceException("Could not execute audited outbox redrive", failure);
        }
    }

    private static void lockIdempotencyKey(Connection connection, OutboxRedriveRequest request) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
            statement.setString(1, request.tenantId() + ":" + request.idempotencyKeyHash());
            statement.execute();
        }
    }

    private static OutboxRedriveReceipt findReceipt(Connection connection, OutboxRedriveRequest request)
            throws SQLException {
        String sql = """
                SELECT request_fingerprint, event_id, actor_id, reason, redriven_at
                FROM real_estate_outbox_redrive_audit
                WHERE tenant_id = ? AND idempotency_key_hash = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, request.tenantId().value());
            statement.setString(2, request.idempotencyKeyHash());
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) return null;
                if (!request.requestFingerprint().equals(row.getString("request_fingerprint"))) {
                    throw new ParcelPersistenceException("outbox redrive idempotency key was reused with a different request");
                }
                return new OutboxRedriveReceipt(row.getObject("event_id", java.util.UUID.class),
                        row.getString("actor_id"), row.getString("reason"),
                        row.getTimestamp("redriven_at").toInstant(), true);
            }
        }
    }

    private static void rollback(Connection connection, Throwable original) {
        try { connection.rollback(); } catch (SQLException rollbackFailure) {
            original.addSuppressed(rollbackFailure);
        }
    }
}
