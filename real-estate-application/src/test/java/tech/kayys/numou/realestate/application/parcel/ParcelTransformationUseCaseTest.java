package tech.kayys.numou.realestate.application.parcel;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.domain.identifier.LandParcelId;
import tech.kayys.numou.realestate.domain.identifier.ParcelLineageId;
import tech.kayys.numou.realestate.domain.parcel.LandParcel;
import tech.kayys.numou.realestate.domain.parcel.ParcelLineage;
import tech.kayys.numou.realestate.domain.parcel.ParcelLineageType;
import tech.kayys.numou.realestate.domain.parcel.ParcelStatus;
import tech.kayys.numou.realestate.spi.parcel.ParcelTransformationRecorded;
import tech.kayys.numou.realestate.spi.parcel.ParcelTransformationUnitOfWork;
import tech.kayys.numou.realestate.spi.parcel.StoredParcelTransformation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ParcelTransformationUseCaseTest {
    private static final TenantId TENANT = TenantId.of(
            UUID.fromString("a0b1c2d3-e4f5-4678-9012-3456789abcde"));
    private static final Instant NOW = Instant.parse("2026-01-02T00:00:00Z");

    @Test
    void subdivisionSupersedesSourceCreatesActiveSuccessorsAndWritesOutboxAtomically() {
        var sourceId = LandParcelId.generate();
        var firstSuccessor = LandParcelId.generate();
        var secondSuccessor = LandParcelId.generate();
        var store = new InMemoryUnitOfWork();
        store.seed(LandParcel.record(TENANT, sourceId, NOW.minusSeconds(10)).activate(NOW.minusSeconds(5)));

        var command = command(ParcelLineageType.SUBDIVISION, List.of(sourceId),
                List.of(firstSuccessor, secondSuccessor), Map.of(sourceId, 2L), "request-1");
        var lineage = new ParcelTransformationUseCase(store).execute(command);

        assertEquals(List.of(sourceId), lineage.sourceParcelIds());
        assertEquals(ParcelStatus.SUPERSEDED, store.parcel(sourceId).orElseThrow().status());
        assertEquals(ParcelStatus.ACTIVE, store.parcel(firstSuccessor).orElseThrow().status());
        assertEquals(ParcelStatus.ACTIVE, store.parcel(secondSuccessor).orElseThrow().status());
        assertEquals(1, store.lineages.size());
        assertEquals(1, store.events.size());
        assertEquals(lineage.id(), store.events.getFirst().lineageId());
    }

    @Test
    void identicalRetryReturnsOriginalLineageWithoutDuplicatingWrites() {
        var sourceId = LandParcelId.generate();
        var successorOne = LandParcelId.generate();
        var successorTwo = LandParcelId.generate();
        var store = new InMemoryUnitOfWork();
        store.seed(LandParcel.record(TENANT, sourceId, NOW.minusSeconds(10)).activate(NOW.minusSeconds(5)));
        var command = command(ParcelLineageType.SUBDIVISION, List.of(sourceId),
                List.of(successorOne, successorTwo), Map.of(sourceId, 2L), "retry-key");

        var useCase = new ParcelTransformationUseCase(store);
        var first = useCase.execute(command);
        var retry = useCase.execute(command);

        assertEquals(first, retry);
        assertEquals(1, store.lineages.size());
        assertEquals(1, store.events.size());
    }

    @Test
    void reusingIdempotencyKeyForDifferentPayloadIsRejected() {
        var sourceId = LandParcelId.generate();
        var store = new InMemoryUnitOfWork();
        store.seed(LandParcel.record(TENANT, sourceId, NOW.minusSeconds(10)).activate(NOW.minusSeconds(5)));
        var first = command(ParcelLineageType.SUBDIVISION, List.of(sourceId),
                List.of(LandParcelId.generate(), LandParcelId.generate()), Map.of(sourceId, 2L), "same-key");
        new ParcelTransformationUseCase(store).execute(first);

        var different = command(ParcelLineageType.SUBDIVISION, List.of(sourceId),
                List.of(LandParcelId.generate(), LandParcelId.generate()), Map.of(sourceId, 2L), "same-key");
        assertThrows(ParcelTransformationIdempotencyConflictException.class,
                () -> new ParcelTransformationUseCase(store).execute(different));
    }

    @Test
    void staleRevisionOrMissingTenantScopedSourceDoesNotWriteAnything() {
        var sourceId = LandParcelId.generate();
        var store = new InMemoryUnitOfWork();
        store.seed(LandParcel.record(TENANT, sourceId, NOW.minusSeconds(10)).activate(NOW.minusSeconds(5)));
        var stale = command(ParcelLineageType.SUBDIVISION, List.of(sourceId),
                List.of(LandParcelId.generate(), LandParcelId.generate()), Map.of(sourceId, 99L), "stale");
        assertThrows(ParcelTransformationException.class, () -> new ParcelTransformationUseCase(store).execute(stale));
        assertTrue(store.lineages.isEmpty());
        assertTrue(store.events.isEmpty());

        var otherTenant = TenantId.generate();
        var missing = new ParcelTransformationCommand(otherTenant, ParcelLineageId.generate(),
                ParcelLineageType.SUBDIVISION, List.of(sourceId),
                List.of(LandParcelId.generate(), LandParcelId.generate()), Map.of(sourceId, 2L),
                "missing", NOW, NOW, Optional.empty());
        assertThrows(ParcelTransformationException.class, () -> new ParcelTransformationUseCase(store).execute(missing));
        assertTrue(store.lineages.isEmpty());
        assertTrue(store.events.isEmpty());
    }

    private static ParcelTransformationCommand command(
            ParcelLineageType type, List<LandParcelId> sources, List<LandParcelId> successors,
            Map<LandParcelId, Long> revisions, String key
    ) {
        return new ParcelTransformationCommand(TENANT, ParcelLineageId.generate(), type,
                sources, successors, revisions, key, NOW, NOW, Optional.empty());
    }

    private static final class InMemoryUnitOfWork implements ParcelTransformationUnitOfWork {
        private Map<String, LandParcel> parcels = new HashMap<>();
        private Map<String, StoredParcelTransformation> lineages = new HashMap<>();
        private List<ParcelTransformationRecorded> events = new ArrayList<>();

        void seed(LandParcel parcel) {
            parcels.put(key(parcel.tenantId(), parcel.id()), parcel);
        }

        Optional<LandParcel> parcel(LandParcelId id) {
            return parcels.values().stream().filter(value -> value.id().equals(id)).findFirst();
        }

        @Override
        public <T> T execute(java.util.function.Function<Transaction, T> work) {
            var workingParcels = new HashMap<>(parcels);
            var workingLineages = new HashMap<>(lineages);
            var workingEvents = new ArrayList<>(events);
            Transaction transaction = new Transaction() {
                @Override
                public Optional<LandParcel> findParcel(TenantId tenantId, LandParcelId parcelId) {
                    return Optional.ofNullable(workingParcels.get(key(tenantId, parcelId)));
                }

                @Override
                public Optional<StoredParcelTransformation> findByIdempotencyKey(TenantId tenantId, String idempotencyKey) {
                    return Optional.ofNullable(workingLineages.get(tenantId + "|" + idempotencyKey));
                }

                @Override
                public void insertParcel(LandParcel parcel) {
                    if (workingParcels.putIfAbsent(key(parcel.tenantId(), parcel.id()), parcel) != null) {
                        throw new ParcelTransformationException("duplicate parcel");
                    }
                }

                @Override
                public void updateParcel(LandParcel parcel, long expectedRevision) {
                    String key = key(parcel.tenantId(), parcel.id());
                    LandParcel current = workingParcels.get(key);
                    if (current == null || current.revision() != expectedRevision) {
                        throw new ParcelTransformationException("optimistic concurrency conflict");
                    }
                    workingParcels.put(key, parcel);
                }

                @Override
                public void insertLineage(ParcelLineage lineage, String idempotencyKey, String requestFingerprint) {
                    String key = lineage.tenantId() + "|" + idempotencyKey;
                    if (workingLineages.putIfAbsent(key, new StoredParcelTransformation(requestFingerprint, lineage)) != null) {
                        throw new ParcelTransformationException("duplicate idempotency key");
                    }
                }

                @Override
                public void appendOutboxEvent(ParcelTransformationRecorded event) {
                    workingEvents.add(event);
                }
            };
            T result = work.apply(transaction);
            parcels = workingParcels;
            lineages = workingLineages;
            events = workingEvents;
            return result;
        }

        private static String key(TenantId tenantId, LandParcelId id) {
            return tenantId + "|" + id;
        }
    }
}
