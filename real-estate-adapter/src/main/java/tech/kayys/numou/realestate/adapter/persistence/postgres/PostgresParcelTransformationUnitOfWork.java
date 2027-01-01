package tech.kayys.numou.realestate.adapter.persistence.postgres;

import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.domain.identifier.LandParcelId;
import tech.kayys.numou.realestate.domain.identifier.ParcelLineageId;
import tech.kayys.numou.realestate.domain.parcel.ExternalParcelReference;
import tech.kayys.numou.realestate.domain.parcel.LandParcel;
import tech.kayys.numou.realestate.domain.parcel.ParcelLineage;
import tech.kayys.numou.realestate.domain.parcel.ParcelLineageType;
import tech.kayys.numou.realestate.domain.parcel.ParcelStatus;
import tech.kayys.numou.realestate.spi.parcel.ParcelTransformationRecorded;
import tech.kayys.numou.realestate.spi.parcel.ParcelTransformationUnitOfWork;
import tech.kayys.numou.realestate.spi.parcel.StoredParcelTransformation;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * PostgreSQL implementation of the parcel transformation unit of work.
 *
 * <p>The supplied DataSource is owned/configured by the host application. Schema
 * migration is managed by the deployment's migration runner using the versioned
 * SQL resources in this module.</p>
 */
public final class PostgresParcelTransformationUnitOfWork implements ParcelTransformationUnitOfWork {
    private final DataSource dataSource;
    private final TrustedTenantContext tenantContext;

    public PostgresParcelTransformationUnitOfWork(DataSource dataSource, TrustedTenantContext tenantContext) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource cannot be null");
        this.tenantContext = Objects.requireNonNull(tenantContext, "tenantContext cannot be null");
    }

    @Override
    public <T> T execute(Function<Transaction, T> work) {
        Objects.requireNonNull(work, "work cannot be null");
        TenantId trustedTenant = Objects.requireNonNull(tenantContext.currentTenantId(),
                "trusted tenant context is required for parcel persistence");
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            int previousIsolation = connection.getTransactionIsolation();
            connection.setAutoCommit(false);
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            try {
                setTransactionTenant(connection, trustedTenant);
                T result = work.apply(new PostgresTransaction(connection, trustedTenant));
                connection.commit();
                return result;
            } catch (RuntimeException | Error failure) {
                rollback(connection, failure);
                throw failure;
            } catch (SQLException failure) {
                rollback(connection, failure);
                throw persistence("Could not commit PostgreSQL parcel transaction", failure);
            } finally {
                try {
                    connection.setTransactionIsolation(previousIsolation);
                    connection.setAutoCommit(previousAutoCommit);
                } catch (SQLException resetFailure) {
                    // Closing the connection returns it to the pool; do not mask the transaction result.
                }
            }
        } catch (SQLException failure) {
            throw new ParcelPersistenceException("PostgreSQL parcel transaction failed", failure);
        }
    }

    private static void setTransactionTenant(Connection connection, TenantId tenantId) throws SQLException {
        // `true` makes the setting transaction-local; it cannot leak through a pooled connection.
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT set_config('app.tenant_id', ?, true)")) {
            statement.setString(1, tenantId.value().toString());
            statement.execute();
        }
    }

    private static void rollback(Connection connection, Throwable original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            original.addSuppressed(rollbackFailure);
        }
    }

    private static final class PostgresTransaction implements Transaction {
        private final Connection connection;
        private final TenantId trustedTenant;

        private PostgresTransaction(Connection connection, TenantId trustedTenant) {
            this.connection = connection;
            this.trustedTenant = trustedTenant;
        }

        private void requireTenant(TenantId requestedTenant) {
            if (!trustedTenant.equals(Objects.requireNonNull(requestedTenant, "tenantId cannot be null"))) {
                throw new SecurityException("requested tenant does not match the authenticated database context");
            }
        }

        @Override
        public Optional<LandParcel> findParcel(TenantId tenantId, LandParcelId parcelId) {
            requireTenant(tenantId);
            String sql = """
                    SELECT status, revision, external_scheme, external_jurisdiction,
                           external_issuing_authority, external_identifier, created_at, updated_at
                    FROM real_estate_land_parcel
                    WHERE tenant_id = ? AND parcel_id = ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setObject(1, tenantId.value());
                statement.setObject(2, parcelId.value());
                try (ResultSet row = statement.executeQuery()) {
                    if (!row.next()) {
                        return Optional.empty();
                    }
                    Optional<ExternalParcelReference> external = Optional.empty();
                    String scheme = row.getString("external_scheme");
                    if (scheme != null) {
                        external = Optional.of(new ExternalParcelReference(
                                scheme,
                                row.getString("external_jurisdiction"),
                                row.getString("external_issuing_authority"),
                                row.getString("external_identifier")));
                    }
                    return Optional.of(new LandParcel(
                            tenantId,
                            parcelId,
                            ParcelStatus.valueOf(row.getString("status")),
                            row.getLong("revision"),
                            external,
                            row.getTimestamp("created_at").toInstant(),
                            row.getTimestamp("updated_at").toInstant()));
                }
            } catch (SQLException failure) {
                throw persistence("Could not load tenant-scoped parcel", failure);
            }
        }

        @Override
        public Optional<StoredParcelTransformation> findByIdempotencyKey(TenantId tenantId, String idempotencyKey) {
            requireTenant(tenantId);
            // Serialize same-key submissions before checking the receipt. Hash collisions only serialize
            // unrelated requests; the unique tenant/key constraint remains the correctness backstop.
            try (PreparedStatement lock = connection.prepareStatement(
                    "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                lock.setString(1, tenantId + ":" + idempotencyKey);
                lock.execute();
            } catch (SQLException failure) {
                throw persistence("Could not acquire idempotency transaction lock", failure);
            }

            String sql = """
                    SELECT request_fingerprint, lineage_id
                    FROM real_estate_parcel_transformation_idempotency
                    WHERE tenant_id = ? AND idempotency_key = ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setObject(1, tenantId.value());
                statement.setString(2, idempotencyKey);
                try (ResultSet row = statement.executeQuery()) {
                    if (!row.next()) {
                        return Optional.empty();
                    }
                    ParcelLineage lineage = loadLineage(tenantId, row.getObject("lineage_id", UUID.class));
                    return Optional.of(new StoredParcelTransformation(
                            row.getString("request_fingerprint"), lineage));
                }
            } catch (SQLException failure) {
                throw persistence("Could not load idempotency receipt", failure);
            }
        }

        @Override
        public void insertParcel(LandParcel parcel) {
            requireTenant(parcel.tenantId());
            String sql = """
                    INSERT INTO real_estate_land_parcel (
                        tenant_id, parcel_id, status, revision, external_scheme, external_jurisdiction,
                        external_issuing_authority, external_identifier, created_at, updated_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindParcel(statement, parcel);
                statement.executeUpdate();
            } catch (SQLException failure) {
                throw persistence("Could not insert parcel", failure);
            }
        }

        @Override
        public void updateParcel(LandParcel parcel, long expectedRevision) {
            requireTenant(parcel.tenantId());
            String sql = """
                    UPDATE real_estate_land_parcel
                    SET status = ?, revision = ?, external_scheme = ?, external_jurisdiction = ?,
                        external_issuing_authority = ?, external_identifier = ?, updated_at = ?
                    WHERE tenant_id = ? AND parcel_id = ? AND revision = ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, parcel.status().name());
                statement.setLong(2, parcel.revision());
                bindExternal(statement, 3, parcel.externalReference());
                statement.setTimestamp(7, Timestamp.from(parcel.updatedAt()));
                statement.setObject(8, parcel.tenantId().value());
                statement.setObject(9, parcel.id().value());
                statement.setLong(10, expectedRevision);
                if (statement.executeUpdate() != 1) {
                    throw new ParcelOptimisticLockException("parcel revision changed or parcel is not in tenant scope");
                }
            } catch (SQLException failure) {
                throw persistence("Could not update parcel with expected revision", failure);
            }
        }

        @Override
        public void insertLineage(ParcelLineage lineage, String idempotencyKey, String requestFingerprint) {
            requireTenant(lineage.tenantId());
            String insert = """
                    INSERT INTO real_estate_parcel_lineage
                        (tenant_id, lineage_id, transformation_type, effective_at, recorded_at, authority_reference)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """;
            try (PreparedStatement statement = connection.prepareStatement(insert)) {
                statement.setObject(1, lineage.tenantId().value());
                statement.setObject(2, lineage.id().value());
                statement.setString(3, lineage.type().name());
                statement.setTimestamp(4, Timestamp.from(lineage.effectiveAt()));
                statement.setTimestamp(5, Timestamp.from(lineage.recordedAt()));
                if (lineage.authorityReference().isPresent()) {
                    statement.setString(6, lineage.authorityReference().get());
                } else {
                    statement.setNull(6, Types.VARCHAR);
                }
                statement.executeUpdate();
                insertLineageMembers("real_estate_parcel_lineage_source", lineage.tenantId(),
                        lineage.id(), lineage.sourceParcelIds());
                insertLineageMembers("real_estate_parcel_lineage_successor", lineage.tenantId(),
                        lineage.id(), lineage.successorParcelIds());

                try (PreparedStatement receipt = connection.prepareStatement("""
                        INSERT INTO real_estate_parcel_transformation_idempotency
                            (tenant_id, idempotency_key, request_fingerprint, lineage_id)
                        VALUES (?, ?, ?, ?)
                        """)) {
                    receipt.setObject(1, lineage.tenantId().value());
                    receipt.setString(2, idempotencyKey);
                    receipt.setString(3, requestFingerprint);
                    receipt.setObject(4, lineage.id().value());
                    receipt.executeUpdate();
                }
            } catch (SQLException failure) {
                throw persistence("Could not persist parcel lineage and idempotency receipt", failure);
            }
        }

        @Override
        public void appendOutboxEvent(ParcelTransformationRecorded event) {
            requireTenant(event.tenantId());
            String payload = eventJson(event);
            String sql = """
                    INSERT INTO real_estate_outbox_event (
                        event_id, tenant_id, aggregate_type, aggregate_id, event_type,
                        schema_version, payload, occurred_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?)
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setObject(1, UUID.randomUUID());
                statement.setObject(2, event.tenantId().value());
                statement.setString(3, "ParcelLineage");
                statement.setObject(4, event.lineageId().value());
                statement.setString(5, "real-estate.parcel-transformation-recorded");
                statement.setInt(6, event.schemaVersion());
                statement.setString(7, payload);
                statement.setTimestamp(8, Timestamp.from(event.recordedAt()));
                statement.executeUpdate();
            } catch (SQLException failure) {
                throw persistence("Could not append parcel transformation outbox event", failure);
            }
        }

        private ParcelLineage loadLineage(TenantId tenantId, UUID lineageId) {
            String sql = """
                    SELECT transformation_type, effective_at, recorded_at, authority_reference
                    FROM real_estate_parcel_lineage WHERE tenant_id = ? AND lineage_id = ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setObject(1, tenantId.value());
                statement.setObject(2, lineageId);
                try (ResultSet row = statement.executeQuery()) {
                    if (!row.next()) {
                        throw new ParcelPersistenceException("Idempotency receipt references missing lineage");
                    }
                    return new ParcelLineage(
                            tenantId,
                            ParcelLineageId.of(lineageId),
                            ParcelLineageType.valueOf(row.getString("transformation_type")),
                            loadLineageMembers("real_estate_parcel_lineage_source", tenantId, lineageId),
                            loadLineageMembers("real_estate_parcel_lineage_successor", tenantId, lineageId),
                            row.getTimestamp("effective_at").toInstant(),
                            row.getTimestamp("recorded_at").toInstant(),
                            Optional.ofNullable(row.getString("authority_reference")));
                }
            } catch (SQLException failure) {
                throw persistence("Could not reload immutable parcel lineage", failure);
            }
        }

        private List<LandParcelId> loadLineageMembers(String table, TenantId tenantId, UUID lineageId)
                throws SQLException {
            // Table names are private constants at call sites; values remain parameterized.
            String sql = "SELECT parcel_id FROM " + table
                    + " WHERE tenant_id = ? AND lineage_id = ? ORDER BY ordinal";
            List<LandParcelId> result = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setObject(1, tenantId.value());
                statement.setObject(2, lineageId);
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        result.add(LandParcelId.of(rows.getObject("parcel_id", UUID.class)));
                    }
                }
            }
            return List.copyOf(result);
        }

        private void insertLineageMembers(String table, TenantId tenantId, ParcelLineageId lineageId,
                                          List<LandParcelId> parcelIds) throws SQLException {
            String sql = "INSERT INTO " + table
                    + " (tenant_id, lineage_id, ordinal, parcel_id) VALUES (?, ?, ?, ?)";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (int index = 0; index < parcelIds.size(); index++) {
                    statement.setObject(1, tenantId.value());
                    statement.setObject(2, lineageId.value());
                    statement.setInt(3, index);
                    statement.setObject(4, parcelIds.get(index).value());
                    statement.addBatch();
                }
                statement.executeBatch();
            }
        }
    }

    private static void bindParcel(PreparedStatement statement, LandParcel parcel) throws SQLException {
        statement.setObject(1, parcel.tenantId().value());
        statement.setObject(2, parcel.id().value());
        statement.setString(3, parcel.status().name());
        statement.setLong(4, parcel.revision());
        bindExternal(statement, 5, parcel.externalReference());
        statement.setTimestamp(9, Timestamp.from(parcel.createdAt()));
        statement.setTimestamp(10, Timestamp.from(parcel.updatedAt()));
    }

    private static void bindExternal(PreparedStatement statement, int start,
                                     Optional<ExternalParcelReference> external) throws SQLException {
        if (external.isPresent()) {
            ExternalParcelReference value = external.get();
            statement.setString(start, value.scheme());
            statement.setString(start + 1, value.jurisdiction());
            statement.setString(start + 2, value.issuingAuthority());
            statement.setString(start + 3, value.identifier());
        } else {
            for (int index = 0; index < 4; index++) {
                statement.setNull(start + index, Types.VARCHAR);
            }
        }
    }

    private static String eventJson(ParcelTransformationRecorded event) {
        return "{"
                + "\"schemaVersion\":" + event.schemaVersion() + ","
                + "\"tenantId\":" + quote(event.tenantId().toString()) + ","
                + "\"lineageId\":" + quote(event.lineageId().value().toString()) + ","
                + "\"type\":" + quote(event.type().name()) + ","
                + "\"sourceParcelIds\":" + uuidArray(event.sourceParcelIds().stream()
                        .map(id -> id.value().toString()).toList()) + ","
                + "\"successorParcelIds\":" + uuidArray(event.successorParcelIds().stream()
                        .map(id -> id.value().toString()).toList()) + ","
                + "\"effectiveAt\":" + quote(event.effectiveAt().toString()) + ","
                + "\"recordedAt\":" + quote(event.recordedAt().toString())
                + "}";
    }

    private static String uuidArray(List<String> values) {
        return "[" + values.stream().map(PostgresParcelTransformationUnitOfWork::quote)
                .reduce((left, right) -> left + "," + right).orElse("") + "]";
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
    }

    private static ParcelPersistenceException persistence(String message, SQLException failure) {
        return new ParcelPersistenceException(message, failure);
    }
}
