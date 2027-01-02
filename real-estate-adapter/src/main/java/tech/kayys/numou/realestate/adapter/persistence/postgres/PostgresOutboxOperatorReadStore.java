package tech.kayys.numou.realestate.adapter.persistence.postgres;

import tech.kayys.numou.realestate.spi.outbox.*;
import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Tenant-scoped, keyset-paginated metadata reads. Event payload and raw error fields are never selected. */
public final class PostgresOutboxOperatorReadStore implements OutboxOperatorReadStore {
    private final DataSource dataSource;
    private final TrustedTenantContext tenantContext;

    public PostgresOutboxOperatorReadStore(DataSource dataSource, TrustedTenantContext tenantContext) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource cannot be null");
        this.tenantContext = Objects.requireNonNull(tenantContext, "tenantContext cannot be null");
    }

    @Override
    public OutboxOperatorPage<OutboxDeadLetterSummary, OutboxDeadLetterCursor> findDeadLetters(
            OutboxDeadLetterQuery query) {
        Objects.requireNonNull(query, "query cannot be null");
        requireTenant(query.tenantId());
        StringBuilder sql = new StringBuilder("""
                SELECT event_id, aggregate_type, aggregate_id, event_type, schema_version,
                       occurred_at, attempts, dead_lettered_at
                FROM real_estate_outbox_event
                WHERE tenant_id = ? AND dead_lettered_at IS NOT NULL AND published_at IS NULL
                """);
        List<Object> args = new ArrayList<>();
        args.add(query.tenantId().value());
        if (query.eventType() != null) { sql.append(" AND event_type = ?"); args.add(query.eventType()); }
        if (query.occurredFrom() != null) { sql.append(" AND occurred_at >= ?"); args.add(Timestamp.from(query.occurredFrom())); }
        if (query.occurredUntil() != null) { sql.append(" AND occurred_at <= ?"); args.add(Timestamp.from(query.occurredUntil())); }
        if (query.cursor() != null) {
            sql.append(" AND (occurred_at, event_id) < (?, ?)");
            args.add(Timestamp.from(query.cursor().occurredAt()));
            args.add(query.cursor().eventId());
        }
        sql.append(" ORDER BY occurred_at DESC, event_id DESC LIMIT ?");
        args.add(query.limit() + 1);
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            setTransactionTenant(connection, query.tenantId());
            try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            bind(statement, args);
            try (ResultSet rows = statement.executeQuery()) {
                List<OutboxDeadLetterSummary> items = new ArrayList<>();
                while (rows.next()) items.add(new OutboxDeadLetterSummary(
                        rows.getObject("event_id", java.util.UUID.class),
                        rows.getString("aggregate_type"), rows.getObject("aggregate_id", java.util.UUID.class),
                        rows.getString("event_type"), rows.getInt("schema_version"),
                        rows.getTimestamp("occurred_at").toInstant(), rows.getInt("attempts"),
                        rows.getTimestamp("dead_lettered_at").toInstant()));
                boolean more = items.size() > query.limit();
                if (more) items.remove(items.size() - 1);
                OutboxDeadLetterCursor next = more && !items.isEmpty()
                        ? new OutboxDeadLetterCursor(items.get(items.size()-1).occurredAt(),
                            items.get(items.size()-1).eventId()) : null;
                connection.commit();
                return new OutboxOperatorPage<>(items, next);
            }
            }
        } catch (SQLException failure) {
            throw new ParcelPersistenceException("Could not inspect tenant outbox dead letters", failure);
        }
    }

    @Override
    public OutboxOperatorPage<OutboxRedriveHistoryEntry, OutboxRedriveHistoryCursor> findRedriveHistory(
            OutboxRedriveHistoryQuery query) {
        Objects.requireNonNull(query, "query cannot be null");
        requireTenant(query.tenantId());
        StringBuilder sql = new StringBuilder("""
                SELECT event_id, actor_id, reason, redriven_at, idempotency_key_hash
                FROM real_estate_outbox_redrive_audit
                WHERE tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(query.tenantId().value());
        if (query.redrivenFrom() != null) { sql.append(" AND redriven_at >= ?"); args.add(Timestamp.from(query.redrivenFrom())); }
        if (query.redrivenUntil() != null) { sql.append(" AND redriven_at <= ?"); args.add(Timestamp.from(query.redrivenUntil())); }
        if (query.cursor() != null) {
            sql.append(" AND (redriven_at, event_id, idempotency_key_hash) < (?, ?, ?)");
            args.add(Timestamp.from(query.cursor().redrivenAt()));
            args.add(query.cursor().eventId());
            args.add(query.cursor().idempotencyKeyHash());
        }
        sql.append(" ORDER BY redriven_at DESC, event_id DESC, idempotency_key_hash DESC LIMIT ?");
        args.add(query.limit() + 1);
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            setTransactionTenant(connection, query.tenantId());
            try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            bind(statement, args);
            try (ResultSet rows = statement.executeQuery()) {
                List<OutboxRedriveHistoryEntry> items = new ArrayList<>();
                while (rows.next()) items.add(new OutboxRedriveHistoryEntry(
                        rows.getObject("event_id", java.util.UUID.class), rows.getString("actor_id"),
                        rows.getString("reason"), rows.getTimestamp("redriven_at").toInstant(),
                        rows.getString("idempotency_key_hash").strip()));
                boolean more = items.size() > query.limit();
                if (more) items.remove(items.size() - 1);
                OutboxRedriveHistoryCursor next = more && !items.isEmpty()
                        ? new OutboxRedriveHistoryCursor(items.get(items.size()-1).redrivenAt(),
                            items.get(items.size()-1).eventId(), items.get(items.size()-1).idempotencyKeyHash()) : null;
                connection.commit();
                return new OutboxOperatorPage<>(items, next);
            }
            }
        } catch (SQLException failure) {
            throw new ParcelPersistenceException("Could not inspect tenant outbox redrive history", failure);
        }
    }

    private void requireTenant(tech.kayys.numou.foundation.domain.tenant.TenantId requestedTenant) {
        var trustedTenant = Objects.requireNonNull(tenantContext.currentTenantId(),
                "trusted tenant context is required for outbox operator reads");
        if (!trustedTenant.equals(Objects.requireNonNull(requestedTenant, "tenantId cannot be null"))) {
            throw new SecurityException("outbox inspection tenant does not match authenticated database context");
        }
    }

    private static void setTransactionTenant(java.sql.Connection connection,
            tech.kayys.numou.foundation.domain.tenant.TenantId tenantId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT set_config('app.tenant_id', ?, true)")) {
            statement.setString(1, tenantId.value().toString());
            statement.execute();
        }
    }

    private static void bind(PreparedStatement statement, List<Object> args) throws SQLException {
        for (int i = 0; i < args.size(); i++) {
            Object value = args.get(i);
            if (value instanceof java.util.UUID uuid) statement.setObject(i + 1, uuid);
            else if (value instanceof Timestamp timestamp) statement.setTimestamp(i + 1, timestamp);
            else if (value instanceof Integer number) statement.setInt(i + 1, number);
            else statement.setObject(i + 1, value);
        }
    }
}
