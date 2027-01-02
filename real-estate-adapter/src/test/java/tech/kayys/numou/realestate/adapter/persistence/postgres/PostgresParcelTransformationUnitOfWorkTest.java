package tech.kayys.numou.realestate.adapter.persistence.postgres;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.application.parcel.ParcelTransformationCommand;
import tech.kayys.numou.realestate.application.parcel.ParcelTransformationIdempotencyConflictException;
import tech.kayys.numou.realestate.application.parcel.ParcelTransformationUseCase;
import tech.kayys.numou.realestate.domain.identifier.LandParcelId;
import tech.kayys.numou.realestate.domain.identifier.ParcelLineageId;
import tech.kayys.numou.realestate.domain.parcel.LandParcel;
import tech.kayys.numou.realestate.domain.parcel.ParcelLineageType;
import tech.kayys.numou.realestate.domain.parcel.ParcelStatus;
import tech.kayys.numou.realestate.spi.parcel.ParcelTransformationUnitOfWork;
import tech.kayys.numou.realestate.spi.outbox.LeasedOutboxMessage;
import tech.kayys.numou.realestate.adapter.persistence.postgres.PostgresOutboxOperationalReadStore;
import tech.kayys.numou.realestate.application.outbox.OutboxDispatcher;
import tech.kayys.numou.realestate.application.outbox.OutboxDispatchPolicy;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.Duration;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PostgreSQL integration tests. CI supplies a disposable PostgreSQL service.
 * Run with REAL_ESTATE_TEST_DB_URL, REAL_ESTATE_TEST_DB_USER and
 * REAL_ESTATE_TEST_DB_PASSWORD set to an isolated database.
 */
class PostgresParcelTransformationUnitOfWorkTest {
    private static final TenantId TENANT = TenantId.generate();
    private static final Instant NOW = Instant.parse("2099-01-02T00:00:00Z");
    private static DataSource dataSource;
    private static ParcelTransformationUnitOfWork unitOfWork;

    @BeforeAll
    static void migrate() throws Exception {
        PGSimpleDataSource postgres = new PGSimpleDataSource();
        postgres.setServerNames(new String[]{"localhost"});
        postgres.setPortNumbers(new int[]{5432});
        postgres.setDatabaseName("real_estate_test");
        postgres.setUser(requiredEnv("REAL_ESTATE_TEST_DB_USER"));
        postgres.setPassword(requiredEnv("REAL_ESTATE_TEST_DB_PASSWORD"));
        dataSource = postgres;
        unitOfWork = new PostgresParcelTransformationUnitOfWork(dataSource, () -> TENANT);

        String parcelMigration;
        try (InputStream input = PostgresParcelTransformationUnitOfWorkTest.class.getResourceAsStream(
                "/db/migration/V1__parcel_transformation_persistence.sql")) {
            if (input == null) throw new IllegalStateException("parcel persistence migration resource is missing");
            parcelMigration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        executeMigration(parcelMigration);

        String outboxMigration;
        try (InputStream input = PostgresParcelTransformationUnitOfWorkTest.class.getResourceAsStream(
                "/db/migration/V2__outbox_delivery_leases.sql")) {
            if (input == null) throw new IllegalStateException("outbox migration resource is missing");
            outboxMigration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        executeMigration(outboxMigration);

        String operatorMigration;
        try (InputStream input = PostgresParcelTransformationUnitOfWorkTest.class.getResourceAsStream(
                "/db/migration/V3__audited_outbox_redrive.sql")) {
            if (input == null) throw new IllegalStateException("audited outbox migration resource is missing");
            operatorMigration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        executeMigration(operatorMigration);

        String operatorIndexMigration;
        try (InputStream input = PostgresParcelTransformationUnitOfWorkTest.class.getResourceAsStream(
                "/db/migration/V4__outbox_operator_read_indexes.sql")) {
            if (input == null) throw new IllegalStateException("outbox operator index migration resource is missing");
            operatorIndexMigration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        executeMigration(operatorIndexMigration);
    }

    private static void executeMigration(String migration) throws Exception {
        String withoutComments = migration.replaceAll("(?m)^\\s*--.*$", "");
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            for (String sql : withoutComments.split(";")) {
                if (!sql.isBlank()) statement.execute(sql);
            }
        }
    }

    @BeforeEach
    void cleanDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    TRUNCATE TABLE real_estate_outbox_redrive_audit,
                        real_estate_outbox_event,
                        real_estate_parcel_transformation_idempotency,
                        real_estate_parcel_lineage_source,
                        real_estate_parcel_lineage_successor,
                        real_estate_parcel_lineage,
                        real_estate_land_parcel CASCADE
                    """);
        }
    }

    @Test
    void persistsParcelChangesLineageIdempotencyAndOutboxInOneTransaction() {
        LandParcel source = activeParcel(LandParcelId.generate());
        seed(source);
        LandParcelId first = LandParcelId.generate();
        LandParcelId second = LandParcelId.generate();
        ParcelTransformationCommand command = command(source.id(), List.of(first, second), "db-request");

        var result = new ParcelTransformationUseCase(unitOfWork).execute(command);
        var retry = new ParcelTransformationUseCase(unitOfWork).execute(command);

        assertEquals(result, retry);
        assertEquals(ParcelStatus.SUPERSEDED, load(source.id()).orElseThrow().status());
        assertEquals(ParcelStatus.ACTIVE, load(first).orElseThrow().status());
        assertEquals(ParcelStatus.ACTIVE, load(second).orElseThrow().status());
        assertEquals(1, count("real_estate_parcel_lineage"));
        assertEquals(1, count("real_estate_parcel_transformation_idempotency"));
        assertEquals(1, count("real_estate_outbox_event"));
        assertEquals(1, count("real_estate_parcel_lineage_source"));
        assertEquals(2, count("real_estate_parcel_lineage_successor"));
    }

    @Test
    void sameKeyDifferentPayloadIsRejectedWithoutAdditionalWrites() {
        LandParcel source = activeParcel(LandParcelId.generate());
        seed(source);
        var useCase = new ParcelTransformationUseCase(unitOfWork);
        useCase.execute(command(source.id(),
                List.of(LandParcelId.generate(), LandParcelId.generate()), "collision"));

        var different = command(source.id(),
                List.of(LandParcelId.generate(), LandParcelId.generate()), "collision");
        assertThrows(ParcelTransformationIdempotencyConflictException.class,
                () -> useCase.execute(different));
        assertEquals(1, count("real_estate_parcel_lineage"));
        assertEquals(1, count("real_estate_outbox_event"));
    }

    @Test
    void tenantScopedLookupDoesNotRevealAnotherTenantsParcel() {
        LandParcel source = activeParcel(LandParcelId.generate());
        seed(source);
        ParcelTransformationCommand foreignTenant = new ParcelTransformationCommand(
                TenantId.generate(), ParcelLineageId.generate(), ParcelLineageType.SUBDIVISION,
                List.of(source.id()), List.of(LandParcelId.generate(), LandParcelId.generate()),
                Map.of(source.id(), source.revision()), "foreign", NOW, NOW, Optional.empty());

        assertThrows(RuntimeException.class,
                () -> new ParcelTransformationUseCase(unitOfWork).execute(foreignTenant));
        assertEquals(ParcelStatus.ACTIVE, load(source.id()).orElseThrow().status());
        assertEquals(0, count("real_estate_parcel_lineage"));
        assertEquals(0, count("real_estate_outbox_event"));
    }

    @Test
    void lineageUniquenessFailureRollsBackEarlierParcelWrites() {
        LandParcel firstSource = activeParcel(LandParcelId.generate());
        LandParcel secondSource = activeParcel(LandParcelId.generate());
        seed(firstSource);
        seed(secondSource);
        ParcelLineageId reusedLineageId = ParcelLineageId.generate();

        var first = new ParcelTransformationCommand(TENANT, reusedLineageId, ParcelLineageType.SUBDIVISION,
                List.of(firstSource.id()), List.of(LandParcelId.generate(), LandParcelId.generate()),
                Map.of(firstSource.id(), firstSource.revision()), "first", NOW, NOW, Optional.empty());
        new ParcelTransformationUseCase(unitOfWork).execute(first);

        LandParcelId candidate = LandParcelId.generate();
        var second = new ParcelTransformationCommand(TENANT, reusedLineageId, ParcelLineageType.SUBDIVISION,
                List.of(secondSource.id()), List.of(candidate, LandParcelId.generate()),
                Map.of(secondSource.id(), secondSource.revision()), "second", NOW, NOW, Optional.empty());
        assertThrows(RuntimeException.class, () -> new ParcelTransformationUseCase(unitOfWork).execute(second));

        assertEquals(ParcelStatus.ACTIVE, load(secondSource.id()).orElseThrow().status());
        assertTrue(load(candidate).isEmpty());
        assertEquals(1, count("real_estate_parcel_lineage"));
        assertEquals(1, count("real_estate_outbox_event"));
    }

    @Test
    void outboxClaimUsesLeaseFencingAndAcknowledgement() {
        LandParcel source = activeParcel(LandParcelId.generate());
        seed(source);
        new ParcelTransformationUseCase(unitOfWork).execute(command(source.id(),
                List.of(LandParcelId.generate(), LandParcelId.generate()), "lease-ack"));
        var store = new PostgresOutboxEventStore(dataSource, testWorkerContext());

        List<LeasedOutboxMessage> first = store.claim("worker-a", 10, NOW, Duration.ofSeconds(30));
        assertEquals(1, first.size());
        assertTrue(store.claim("worker-b", 10, NOW, Duration.ofSeconds(30)).isEmpty());
        var leased = first.get(0);
        assertThrows(RuntimeException.class,
                () -> store.markPublished(leased.message().eventId(), UUID.randomUUID(), NOW));
        Instant expiredAt = NOW.plusSeconds(31);
        assertThrows(RuntimeException.class,
                () -> store.markPublished(leased.message().eventId(), leased.leaseToken(), expiredAt));
        List<LeasedOutboxMessage> reclaimed = store.claim("worker-b", 10, expiredAt, Duration.ofSeconds(30));
        assertEquals(1, reclaimed.size());
        assertNotEquals(leased.leaseToken(), reclaimed.get(0).leaseToken());
        assertThrows(RuntimeException.class,
                () -> store.markPublished(leased.message().eventId(), leased.leaseToken(), expiredAt));
        store.markPublished(reclaimed.get(0).message().eventId(), reclaimed.get(0).leaseToken(), expiredAt.plusSeconds(1));
        assertTrue(store.claim("worker-c", 10, expiredAt.plusSeconds(2), Duration.ofSeconds(30)).isEmpty());
    }

    @Test
    void outboxRetryDeadLetterAndOperatorRedriveAreBounded() {
        LandParcel source = activeParcel(LandParcelId.generate());
        seed(source);
        new ParcelTransformationUseCase(unitOfWork).execute(command(source.id(),
                List.of(LandParcelId.generate(), LandParcelId.generate()), "lease-retry"));
        var store = new PostgresOutboxEventStore(dataSource, testWorkerContext());

        var first = store.claim("worker-a", 1, NOW, Duration.ofSeconds(5)).get(0);
        Instant retryAt = NOW.plusSeconds(10);
        store.reschedule(first.message().eventId(), first.leaseToken(), retryAt, NOW,
                "temporary broker outage", false);
        assertTrue(store.claim("worker-b", 1, NOW.plusSeconds(9), Duration.ofSeconds(5)).isEmpty());

        var second = store.claim("worker-b", 1, retryAt, Duration.ofSeconds(5)).get(0);
        assertEquals(2, second.message().attempt());
        store.reschedule(second.message().eventId(), second.leaseToken(), retryAt, retryAt,
                "max attempts reached", true);
        assertTrue(store.claim("worker-c", 1, retryAt.plusSeconds(100), Duration.ofSeconds(5)).isEmpty());

        store.redrive(second.message().eventId(), retryAt.plusSeconds(101));
        var redriven = store.claim("operator", 1, retryAt.plusSeconds(101), Duration.ofSeconds(5)).get(0);
        assertEquals(1, redriven.message().attempt());
    }

    @Test
    void dispatcherMovesFailedDeliveryToDeadLetterAtAttemptLimit() {
        LandParcel source = activeParcel(LandParcelId.generate());
        seed(source);
        new ParcelTransformationUseCase(unitOfWork).execute(command(source.id(),
                List.of(LandParcelId.generate(), LandParcelId.generate()), "dispatcher-failure"));
        var dispatcher = new OutboxDispatcher(
                new PostgresOutboxEventStore(dataSource, testWorkerContext()),
                message -> { throw new IllegalStateException("broker unavailable"); },
                new OutboxDispatchPolicy(5, 1, Duration.ofSeconds(30),
                        Duration.ofSeconds(2), Duration.ofSeconds(30)), Clock.fixed(NOW, java.time.ZoneOffset.UTC));

        var report = dispatcher.dispatch("worker-failure", NOW);
        assertEquals(1, report.claimed());
        assertEquals(0, report.published());
        assertEquals(0, report.rescheduled());
        assertEquals(1, report.deadLettered());
    }


    @Test
    void outboxHealthSnapshotReportsReadyLeasedExpiredAndDeadLetterStates() {
        LandParcel source = activeParcel(LandParcelId.generate());
        seed(source);
        new ParcelTransformationUseCase(unitOfWork).execute(command(source.id(),
                List.of(LandParcelId.generate(), LandParcelId.generate()), "health-snapshot"));
        var store = new PostgresOutboxOperationalReadStore(dataSource, testWorkerContext());

        var ready = store.snapshot(NOW.plusSeconds(2));
        assertEquals(1, ready.pending());
        assertEquals(1, ready.ready());
        assertEquals(0, ready.leased());
        assertEquals(0, ready.deadLettered());

        var outbox = new PostgresOutboxEventStore(dataSource, testWorkerContext());
        var lease = outbox.claim("health-worker", 1, NOW.plusSeconds(2), Duration.ofSeconds(5)).get(0);
        var leased = store.snapshot(NOW.plusSeconds(3));
        assertEquals(1, leased.pending());
        assertEquals(1, leased.leased());
        assertEquals(0, leased.ready());

        var expired = store.snapshot(NOW.plusSeconds(8));
        assertEquals(1, expired.expiredLeases());
        assertEquals(1, expired.ready());

        var reclaimed = outbox.claim("dead-letter-worker", 1, NOW.plusSeconds(8), Duration.ofSeconds(5)).get(0);
        outbox.reschedule(reclaimed.message().eventId(), reclaimed.leaseToken(),
                NOW.plusSeconds(9), NOW.plusSeconds(9), "terminal", true);
        var deadLettered = store.snapshot(NOW.plusSeconds(10));
        assertEquals(0, deadLettered.pending());
        assertEquals(1, deadLettered.deadLettered());
    }

    @Test
    void auditedOutboxRedriveIsTenantScopedAtomicAndIdempotent() {
        LandParcel source = activeParcel(LandParcelId.generate());
        seed(source);
        new ParcelTransformationUseCase(unitOfWork).execute(command(source.id(),
                List.of(LandParcelId.generate(), LandParcelId.generate()), "audited-redrive"));
        var deliveryStore = new PostgresOutboxEventStore(dataSource, testWorkerContext());
        var leased = deliveryStore.claim("worker", 1, NOW, Duration.ofSeconds(5)).get(0);
        deliveryStore.reschedule(leased.message().eventId(), leased.leaseToken(),
                NOW.plusSeconds(5), NOW, "terminal", true);

        var command = new tech.kayys.numou.realestate.application.outbox.OutboxRedriveCommand(
                TENANT, leased.message().eventId(), "operator-1", "recover after broker incident",
                "c".repeat(64), NOW.plusSeconds(6));
        var useCase = new tech.kayys.numou.realestate.application.outbox.OutboxRedriveUseCase(
                (tenant, actor) -> { },
                new PostgresOutboxOperatorStore(dataSource, () -> TENANT));

        var foreign = new tech.kayys.numou.realestate.application.outbox.OutboxRedriveCommand(
                TenantId.generate(), leased.message().eventId(), "operator-3", "cross tenant attempt",
                "d".repeat(64), NOW.plusSeconds(5));
        assertThrows(RuntimeException.class, () -> useCase.execute(foreign));
        assertEquals(0, count("real_estate_outbox_redrive_audit"));

        var first = useCase.execute(command);
        assertFalse(first.replayed());
        assertEquals(1, count("real_estate_outbox_redrive_audit"));
        assertEquals(1, deliveryStore.claim("recovery-worker", 1, NOW.plusSeconds(6),
                Duration.ofSeconds(5)).size());

        var replay = useCase.execute(command);
        assertTrue(replay.replayed());
        assertEquals(first.redrivenAt(), replay.redrivenAt());
        assertEquals(1, count("real_estate_outbox_redrive_audit"));

        var conflicting = new tech.kayys.numou.realestate.application.outbox.OutboxRedriveCommand(
                TENANT, leased.message().eventId(), "operator-2", "different reason",
                "c".repeat(64), NOW.plusSeconds(7));
        assertThrows(RuntimeException.class, () -> useCase.execute(conflicting));
        assertEquals(1, count("real_estate_outbox_redrive_audit"));

        var foreignAfterRedrive = new tech.kayys.numou.realestate.application.outbox.OutboxRedriveCommand(
                TenantId.generate(), leased.message().eventId(), "operator-3", "cross tenant attempt",
                "d".repeat(64), NOW.plusSeconds(8));
        assertThrows(RuntimeException.class, () -> useCase.execute(foreignAfterRedrive));
        assertEquals(1, count("real_estate_outbox_redrive_audit"));
    }

    @Test
    void operatorInspectionIsTenantScopedBoundedAndPayloadFree() {
        var delivery = new PostgresOutboxEventStore(dataSource, testWorkerContext());
        UUID firstEvent = createDeadLetter(delivery, "operator-inspect-1");
        UUID secondEvent = createDeadLetter(delivery, "operator-inspect-2");
        var readStore = new PostgresOutboxOperatorReadStore(dataSource, () -> TENANT);

        var firstPage = readStore.findDeadLetters(new tech.kayys.numou.realestate.spi.outbox.OutboxDeadLetterQuery(
                TENANT, null, null, null, null, 1));
        assertEquals(1, firstPage.items().size());
        assertTrue(firstPage.hasMore());
        var secondPage = readStore.findDeadLetters(new tech.kayys.numou.realestate.spi.outbox.OutboxDeadLetterQuery(
                TENANT, null, null, null, firstPage.nextCursor(), 1));
        assertEquals(1, secondPage.items().size());
        assertFalse(secondPage.hasMore());
        assertNotEquals(firstPage.items().get(0).eventId(), secondPage.items().get(0).eventId());
        assertTrue(List.of(firstEvent, secondEvent).contains(firstPage.items().get(0).eventId()));
        assertTrue(List.of(firstEvent, secondEvent).contains(secondPage.items().get(0).eventId()));

        var foreign = new tech.kayys.numou.realestate.spi.outbox.OutboxDeadLetterQuery(
                TenantId.generate(), null, null, null, null, 10);
        assertThrows(SecurityException.class, () -> readStore.findDeadLetters(foreign));

        var operator = new PostgresOutboxOperatorStore(dataSource, () -> TENANT);
        var useCase = new tech.kayys.numou.realestate.application.outbox.OutboxRedriveUseCase(
                (tenant, actor) -> { }, operator);
        int index = 0;
        for (UUID eventId : List.of(firstEvent, secondEvent)) {
            useCase.execute(new tech.kayys.numou.realestate.application.outbox.OutboxRedriveCommand(
                    TENANT, eventId, "inspection-operator", "audited inspection fixture",
                    (index++ == 0 ? "e" : "f").repeat(64), NOW.plusSeconds(20 + index)));
        }
        var history = readStore.findRedriveHistory(
                new tech.kayys.numou.realestate.spi.outbox.OutboxRedriveHistoryQuery(
                        TENANT, null, null, null, 1));
        assertEquals(1, history.items().size());
        assertTrue(history.hasMore());
        var historyNext = readStore.findRedriveHistory(
                new tech.kayys.numou.realestate.spi.outbox.OutboxRedriveHistoryQuery(
                        TENANT, null, null, history.nextCursor(), 1));
        assertEquals(1, historyNext.items().size());
        assertFalse(historyNext.hasMore());
        assertNotEquals(history.items().get(0).eventId(), historyNext.items().get(0).eventId());
        assertTrue(readStore.findRedriveHistory(
                new tech.kayys.numou.realestate.spi.outbox.OutboxRedriveHistoryQuery(
                        TenantId.generate(), null, null, null, 10)).items().isEmpty());
    }

    @Test
    void tenantOperatorReadsRejectMismatchedTrustedTenantBeforeDatabaseAccess() {
        var readStore = new PostgresOutboxOperatorReadStore(dataSource, () -> TENANT);
        var foreignQuery = new tech.kayys.numou.realestate.spi.outbox.OutboxDeadLetterQuery(
                TenantId.generate(), null, null, null, null, 10);
        assertThrows(SecurityException.class, () -> readStore.findDeadLetters(foreignQuery));
    }

    @Test
    void legacyUnauditedOutboxRedriveIsDisabled() {
        var delivery = new PostgresOutboxEventStore(dataSource, testWorkerContext());
        assertThrows(UnsupportedOperationException.class, () -> delivery.redrive(UUID.randomUUID(), NOW));
    }

    @Test
    void tenantOperatorRedriveRejectsMismatchedTrustedTenantBeforeDatabaseAccess() {
        var operator = new PostgresOutboxOperatorStore(dataSource, () -> TENANT);
        var foreignRequest = new tech.kayys.numou.realestate.spi.outbox.OutboxRedriveRequest(
                TenantId.generate(), UUID.randomUUID(), "operator", "unauthorized tenant",
                "a".repeat(64), "b".repeat(64), NOW);
        assertThrows(SecurityException.class, () -> operator.redrive(foreignRequest));
    }

    @Test
    void systemWorkerOperationsFailClosedWithoutRequiredCapability() {
        var denied = new SystemWorkerContext() {
            @Override
            public void requireCapability(String capability) {
                throw new SecurityException("worker capability denied: " + capability);
            }
        };
        var delivery = new PostgresOutboxEventStore(dataSource, denied);
        assertThrows(SecurityException.class, () ->
                delivery.claim("unauthorized-worker", 1, NOW, Duration.ofSeconds(5)));
        var health = new PostgresOutboxOperationalReadStore(dataSource, denied);
        assertThrows(SecurityException.class, () -> health.snapshot(NOW));
    }

    private UUID createDeadLetter(PostgresOutboxEventStore delivery, String key) {
        LandParcel source = activeParcel(LandParcelId.generate());
        seed(source);
        new ParcelTransformationUseCase(unitOfWork).execute(command(source.id(),
                List.of(LandParcelId.generate(), LandParcelId.generate()), key));
        var lease = delivery.claim("inspection-worker", 1, NOW, Duration.ofSeconds(5)).get(0);
        delivery.reschedule(lease.message().eventId(), lease.leaseToken(),
                NOW.plusSeconds(5), NOW, "sensitive raw error should not be exposed", true);
        return lease.message().eventId();
    }

    @Test
    void operatorInspectionIndexesAreInstalled() throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT indexname FROM pg_indexes
                     WHERE schemaname = current_schema()
                       AND indexname IN (
                         'real_estate_outbox_dead_letter_tenant_page_idx',
                         'real_estate_outbox_dead_letter_type_page_idx',
                         'real_estate_outbox_redrive_history_page_idx')
                     """);
             ResultSet rows = statement.executeQuery()) {
            java.util.Set<String> indexes = new java.util.HashSet<>();
            while (rows.next()) indexes.add(rows.getString(1));
            assertEquals(java.util.Set.of(
                    "real_estate_outbox_dead_letter_tenant_page_idx",
                    "real_estate_outbox_dead_letter_type_page_idx",
                    "real_estate_outbox_redrive_history_page_idx"), indexes);
        }
    }

    @Test
    void parcelTransactionRejectsTenantOutsideTrustedContext() {
        TenantId otherTenant = TenantId.generate();
        ParcelTransformationUnitOfWork isolated = new PostgresParcelTransformationUnitOfWork(
                dataSource, () -> otherTenant);
        assertThrows(SecurityException.class,
                () -> isolated.execute(tx -> tx.findParcel(TENANT, LandParcelId.generate())));
    }

    private static LandParcel activeParcel(LandParcelId id) {
        return LandParcel.record(TENANT, id, NOW.minusSeconds(60)).activate(NOW.minusSeconds(30));
    }

    private static ParcelTransformationCommand command(
            LandParcelId source, List<LandParcelId> successors, String key) {
        LandParcel parcel = load(source).orElseThrow();
        return new ParcelTransformationCommand(TENANT, ParcelLineageId.generate(),
                ParcelLineageType.SUBDIVISION, List.of(source), successors,
                Map.of(source, parcel.revision()), key, NOW, NOW, Optional.empty());
    }

    private static void seed(LandParcel parcel) {
        unitOfWork.execute(tx -> {
            tx.insertParcel(parcel);
            return null;
        });
    }

    private static Optional<LandParcel> load(LandParcelId id) {
        return unitOfWork.execute(tx -> tx.findParcel(TENANT, id));
    }

    private static long count(String table) {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement();
             var result = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            result.next();
            return result.getLong(1);
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }


    private static SystemWorkerContext testWorkerContext() {
        return new SystemWorkerContext() {
            @Override
            public void requireCapability(String capability) {
                // The integration test database identity is a dedicated test-only worker principal.
            }

            @Override
            public String databaseRole() {
                return requiredEnv("REAL_ESTATE_TEST_DB_USER");
            }
        };
    }

    private static String requiredEnv(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("required integration-test environment variable is missing: " + key);
        }
        return value;
    }
}
