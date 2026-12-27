package tech.kayys.numou.realestate.domain.parcel;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.domain.identifier.LandParcelId;
import tech.kayys.numou.realestate.domain.identifier.ParcelLineageId;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ParcelLineageTest {
    private static final TenantId TENANT = TenantId.of(
            UUID.fromString("a0b1c2d3-e4f5-4678-9012-3456789abcde"));
    private static final Instant EFFECTIVE = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant RECORDED = EFFECTIVE.plusSeconds(60);

    @Test
    void recordsSubdivisionWithoutMutatingParcelAggregates() {
        var source = LandParcelId.generate();
        var first = LandParcelId.generate();
        var second = LandParcelId.generate();

        var lineage = ParcelLineage.subdivision(TENANT, ParcelLineageId.generate(),
                source, List.of(first, second), EFFECTIVE, RECORDED, Optional.of("authority-case-7"));

        assertEquals(ParcelLineageType.SUBDIVISION, lineage.type());
        assertEquals(List.of(source), lineage.sourceParcelIds());
        assertEquals(List.of(first, second), lineage.successorParcelIds());
        assertEquals(Optional.of("authority-case-7"), lineage.authorityReference());
    }

    @Test
    void recordsAmalgamationWithMultipleSourcesAndOneSuccessor() {
        var first = LandParcelId.generate();
        var second = LandParcelId.generate();
        var successor = LandParcelId.generate();

        var lineage = ParcelLineage.amalgamation(TENANT, ParcelLineageId.generate(),
                List.of(first, second), successor, EFFECTIVE, RECORDED, Optional.empty());

        assertEquals(ParcelLineageType.AMALGAMATION, lineage.type());
        assertEquals(List.of(first, second), lineage.sourceParcelIds());
        assertEquals(List.of(successor), lineage.successorParcelIds());
    }

    @Test
    void rejectsInvalidOperationCardinality() {
        var first = LandParcelId.generate();
        var second = LandParcelId.generate();

        assertThrows(IllegalArgumentException.class, () -> ParcelLineage.subdivision(
                TENANT, ParcelLineageId.generate(), first, List.of(second), EFFECTIVE, RECORDED, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> ParcelLineage.amalgamation(
                TENANT, ParcelLineageId.generate(), List.of(first), second, EFFECTIVE, RECORDED, Optional.empty()));
    }

    @Test
    void rejectsDuplicateAndOverlappingParcelIdentities() {
        var first = LandParcelId.generate();
        var second = LandParcelId.generate();

        assertThrows(IllegalArgumentException.class, () -> ParcelLineage.subdivision(
                TENANT, ParcelLineageId.generate(), first, List.of(second, second),
                EFFECTIVE, RECORDED, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> ParcelLineage.subdivision(
                TENANT, ParcelLineageId.generate(), first, List.of(first, second),
                EFFECTIVE, RECORDED, Optional.empty()));
    }

    @Test
    void snapshotsInputListsAndNormalizesAuthorityReference() {
        var source = LandParcelId.generate();
        var successors = new java.util.ArrayList<>(List.of(LandParcelId.generate(), LandParcelId.generate()));

        var lineage = ParcelLineage.subdivision(TENANT, ParcelLineageId.generate(),
                source, successors, EFFECTIVE, RECORDED, Optional.of(" case-9 "));
        successors.clear();

        assertEquals(2, lineage.successorParcelIds().size());
        assertEquals(Optional.of("case-9"), lineage.authorityReference());
        assertThrows(UnsupportedOperationException.class,
                () -> lineage.successorParcelIds().add(LandParcelId.generate()));
    }

    @Test
    void rejectsTemporalRegressionAndBlankAuthorityReference() {
        var source = LandParcelId.generate();
        var successors = List.of(LandParcelId.generate(), LandParcelId.generate());

        assertThrows(IllegalArgumentException.class, () -> ParcelLineage.subdivision(
                TENANT, ParcelLineageId.generate(), source, successors,
                RECORDED, EFFECTIVE, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> ParcelLineage.subdivision(
                TENANT, ParcelLineageId.generate(), source, successors,
                EFFECTIVE, RECORDED, Optional.of("  ")));
    }
}
