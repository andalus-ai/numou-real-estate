package tech.kayys.numou.realestate.adapter.persistence.postgres;

import tech.kayys.numou.realestate.spi.outbox.LeasedOutboxMessage;
import tech.kayys.numou.realestate.spi.outbox.OutboxEventStore;
import tech.kayys.numou.realestate.spi.outbox.OutboxMessage;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** PostgreSQL lease/claim implementation using SKIP LOCKED and fencing tokens. */
public final class PostgresOutboxEventStore implements OutboxEventStore {
    private final DataSource dataSource;
    private final SystemWorkerContext workerContext;

    public PostgresOutboxEventStore(DataSource dataSource, SystemWorkerContext workerContext) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource cannot be null");
        this.workerContext = Objects.requireNonNull(workerContext, "workerContext cannot be null");
    }

    @Override
    public List<LeasedOutboxMessage> claim(String workerId, int limit, Instant now, Duration leaseDuration) {
        workerContext.requireCapability(SystemWorkerContext.OUTBOX_DISPATCH);
        if (workerId == null || workerId.isBlank()) throw new IllegalArgumentException("workerId cannot be blank");
        if (limit < 1) throw new IllegalArgumentException("limit must be positive");
        Objects.requireNonNull(now, "now cannot be null");
        Objects.requireNonNull(leaseDuration, "leaseDuration cannot be null");
        if (leaseDuration.isZero() || leaseDuration.isNegative()) throw new IllegalArgumentException("leaseDuration must be positive");

        String sql = """
                WITH candidates AS (
                    SELECT event_id
                    FROM real_estate_outbox_event
                    WHERE published_at IS NULL
                      AND dead_lettered_at IS NULL
                      AND available_at <= ?
                      AND (lease_until IS NULL OR lease_until <= ?)
                    ORDER BY available_at, occurred_at, event_id
                    LIMIT ?
                    FOR UPDATE SKIP LOCKED
                )
                UPDATE real_estate_outbox_event AS event
                SET lease_owner = ?, lease_token = gen_random_uuid(),
                    lease_until = ?, attempts = attempts + 1
                FROM candidates
                WHERE event.event_id = candidates.event_id
                RETURNING event.event_id, event.tenant_id, event.aggregate_type,
                          event.aggregate_id, event.event_type, event.schema_version,
                          event.payload::text AS payload, event.occurred_at,
                          event.attempts, event.lease_token, event.lease_until
                """;
        try (var connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            SystemWorkerDatabaseGuard.requireWorkerRole(connection, workerContext);
            statement.setTimestamp(1, Timestamp.from(now));
            statement.setTimestamp(2, Timestamp.from(now));
            statement.setInt(3, limit);
            statement.setString(4, workerId);
            statement.setTimestamp(5, Timestamp.from(now.plus(leaseDuration)));
            List<LeasedOutboxMessage> claimed = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    OutboxMessage message = new OutboxMessage(
                            rows.getObject("event_id", UUID.class),
                            rows.getObject("tenant_id", UUID.class),
                            rows.getString("aggregate_type"),
                            rows.getObject("aggregate_id", UUID.class),
                            rows.getString("event_type"),
                            rows.getInt("schema_version"),
                            rows.getString("payload"),
                            rows.getTimestamp("occurred_at").toInstant(),
                            rows.getInt("attempts"));
                    claimed.add(new LeasedOutboxMessage(message,
                            rows.getObject("lease_token", UUID.class),
                            rows.getTimestamp("lease_until").toInstant()));
                }
            }
            return List.copyOf(claimed);
        } catch (SQLException failure) {
            throw new ParcelPersistenceException("Could not claim transactional outbox events", failure);
        }
    }

    @Override
    public void markPublished(UUID eventId, UUID leaseToken, Instant publishedAt) {
        workerContext.requireCapability(SystemWorkerContext.OUTBOX_DISPATCH);
        String sql = """
                UPDATE real_estate_outbox_event
                SET published_at = ?, lease_owner = NULL, lease_until = NULL, lease_token = NULL,
                    last_error = NULL
                WHERE event_id = ? AND lease_token = ? AND published_at IS NULL
                  AND dead_lettered_at IS NULL AND lease_until > ?
                """;
        try (var connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            SystemWorkerDatabaseGuard.requireWorkerRole(connection, workerContext);
            statement.setTimestamp(1, Timestamp.from(publishedAt));
            statement.setObject(2, eventId);
            statement.setObject(3, leaseToken);
            statement.setTimestamp(4, Timestamp.from(publishedAt));
            requireOne(statement.executeUpdate(), "outbox lease was lost or expired before publish acknowledgement");
        } catch (SQLException failure) {
            throw new ParcelPersistenceException("Could not acknowledge published outbox event", failure);
        }
    }

    @Override
    public void reschedule(UUID eventId, UUID leaseToken, Instant availableAt, Instant failedAt, String error, boolean deadLetter) {
        workerContext.requireCapability(SystemWorkerContext.OUTBOX_DISPATCH);
        String sql = """
                UPDATE real_estate_outbox_event
                SET available_at = ?, last_error = ?, dead_lettered_at = CASE WHEN ? THEN ?::timestamptz ELSE NULL::timestamptz END,
                    lease_owner = NULL, lease_until = NULL, lease_token = NULL
                WHERE event_id = ? AND lease_token = ? AND published_at IS NULL
                  AND dead_lettered_at IS NULL AND lease_until > ?
                """;
        try (var connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            SystemWorkerDatabaseGuard.requireWorkerRole(connection, workerContext);
            statement.setTimestamp(1, Timestamp.from(availableAt));
            statement.setString(2, error == null ? "delivery failed" : error.substring(0, Math.min(error.length(), 2000)));
            statement.setBoolean(3, deadLetter);
            statement.setTimestamp(4, Timestamp.from(failedAt));
            statement.setObject(5, eventId);
            statement.setObject(6, leaseToken);
            statement.setTimestamp(7, Timestamp.from(failedAt));
            requireOne(statement.executeUpdate(), "outbox lease was lost or expired before retry scheduling");
        } catch (SQLException failure) {
            throw new ParcelPersistenceException("Could not schedule outbox retry", failure);
        }
    }

    @Override
    public void redrive(UUID eventId, Instant now) {
        workerContext.requireCapability(SystemWorkerContext.OUTBOX_OPERATOR_REDRIVE);
        String sql = """
                UPDATE real_estate_outbox_event
                SET attempts = 0, available_at = ?, dead_lettered_at = NULL, last_error = NULL,
                    lease_owner = NULL, lease_until = NULL, lease_token = NULL
                WHERE event_id = ? AND published_at IS NULL AND dead_lettered_at IS NOT NULL
                """;
        try (var connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            SystemWorkerDatabaseGuard.requireWorkerRole(connection, workerContext);
            statement.setTimestamp(1, Timestamp.from(now));
            statement.setObject(2, eventId);
            requireOne(statement.executeUpdate(), "outbox event is not dead-lettered or has already been published");
        } catch (SQLException failure) {
            throw new ParcelPersistenceException("Could not redrive dead-lettered outbox event", failure);
        }
    }

    private static void requireOne(int updated, String message) {
        if (updated != 1) throw new ParcelPersistenceException(message);
    }
}
