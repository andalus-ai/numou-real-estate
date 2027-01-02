package tech.kayys.numou.realestate.adapter.persistence.postgres;

import tech.kayys.numou.realestate.spi.outbox.OutboxHealthSnapshot;
import tech.kayys.numou.realestate.spi.outbox.OutboxOperationalReadStore;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** PostgreSQL aggregate-wide operational read model; never returns event payloads or tenant identifiers. */
public final class PostgresOutboxOperationalReadStore implements OutboxOperationalReadStore {
    private final DataSource dataSource;
    private final SystemWorkerContext workerContext;

    public PostgresOutboxOperationalReadStore(DataSource dataSource, SystemWorkerContext workerContext) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource cannot be null");
        this.workerContext = Objects.requireNonNull(workerContext, "workerContext cannot be null");
    }

    @Override
    public OutboxHealthSnapshot snapshot(Instant asOf) {
        Objects.requireNonNull(asOf, "asOf cannot be null");
        workerContext.requireCapability(SystemWorkerContext.OUTBOX_OPERATIONS_READ);
        String sql = """
                SELECT
                    COUNT(*) FILTER (WHERE published_at IS NULL AND dead_lettered_at IS NULL) AS pending,
                    COUNT(*) FILTER (WHERE published_at IS NULL AND dead_lettered_at IS NULL
                        AND available_at <= ? AND (lease_until IS NULL OR lease_until <= ?)) AS ready,
                    COUNT(*) FILTER (WHERE published_at IS NULL AND dead_lettered_at IS NULL
                        AND lease_until IS NOT NULL) AS leased,
                    COUNT(*) FILTER (WHERE published_at IS NULL AND dead_lettered_at IS NULL
                        AND lease_until <= ?) AS expired_leases,
                    COUNT(*) FILTER (WHERE dead_lettered_at IS NOT NULL AND published_at IS NULL) AS dead_lettered,
                    COUNT(*) FILTER (WHERE published_at IS NOT NULL) AS published,
                    COALESCE(EXTRACT(EPOCH FROM (?::timestamptz - MIN(occurred_at)
                        FILTER (WHERE published_at IS NULL AND dead_lettered_at IS NULL))), 0) AS oldest_pending_age,
                    COALESCE(EXTRACT(EPOCH FROM (?::timestamptz - MIN(occurred_at)
                        FILTER (WHERE published_at IS NULL AND dead_lettered_at IS NULL
                            AND available_at <= ? AND (lease_until IS NULL OR lease_until <= ?)))), 0) AS oldest_ready_age
                FROM real_estate_outbox_event
                """;
        try (var connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            SystemWorkerDatabaseGuard.requireWorkerRole(connection, workerContext);
            statement.setTimestamp(1, java.sql.Timestamp.from(asOf));
            statement.setTimestamp(2, java.sql.Timestamp.from(asOf));
            statement.setTimestamp(3, java.sql.Timestamp.from(asOf));
            statement.setTimestamp(4, java.sql.Timestamp.from(asOf));
            statement.setTimestamp(5, java.sql.Timestamp.from(asOf));
            statement.setTimestamp(6, java.sql.Timestamp.from(asOf));
            statement.setTimestamp(7, java.sql.Timestamp.from(asOf));
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) throw new SQLException("outbox health query returned no row");
                return new OutboxHealthSnapshot(
                        row.getLong("pending"),
                        row.getLong("ready"),
                        row.getLong("leased"),
                        row.getLong("expired_leases"),
                        row.getLong("dead_lettered"),
                        row.getLong("published"),
                        Duration.ofNanos(Math.max(0L, (long) (row.getDouble("oldest_pending_age") * 1_000_000_000L))),
                        Duration.ofNanos(Math.max(0L, (long) (row.getDouble("oldest_ready_age") * 1_000_000_000L))));
            }
        } catch (SQLException failure) {
            throw new ParcelPersistenceException("Could not read transactional outbox health", failure);
        }
    }
}
