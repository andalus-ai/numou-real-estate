package tech.kayys.numou.realestate.domain.parcel;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.domain.identifier.LandParcelId;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LandParcelTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");
    private static final TenantId TENANT = TenantId.of(UUID.fromString(
            "a0b1c2d3-e4f5-4678-9012-3456789abcde"));

    @Test
    void recordsTenantScopedParcelAtRevisionOne() {
        var parcel = LandParcel.record(TENANT, LandParcelId.generate(), T0);

        assertEquals(TENANT, parcel.tenantId());
        assertEquals(ParcelStatus.RECORDED, parcel.status());
        assertEquals(1, parcel.revision());
        assertEquals(T0, parcel.createdAt());
        assertEquals(T0, parcel.updatedAt());
        assertEquals(java.util.Optional.empty(), parcel.externalReference());
    }

    @Test
    void referenceAssignmentCreatesNewRevisionWithoutClaimingVerification() {
        var parcel = LandParcel.record(TENANT, LandParcelId.generate(), T0);
        var reference = new ExternalParcelReference(
                "registry", "jurisdiction-x", "authority-x", "P-100"
        );

        var revised = parcel.assignExternalReference(reference, T0.plusSeconds(1));

        assertNotSame(parcel, revised);
        assertEquals(1, parcel.revision());
        assertEquals(2, revised.revision());
        assertEquals(java.util.Optional.of(reference), revised.externalReference());
        assertEquals(ParcelStatus.RECORDED, revised.status());
    }

    @Test
    void assigningTheSameReferenceIsIdempotentWithinTheAggregate() {
        var reference = new ExternalParcelReference("registry", "j", "a", "P-1");
        var parcel = LandParcel.record(TENANT, LandParcelId.generate(), T0)
                .assignExternalReference(reference, T0.plusSeconds(1));

        assertSame(parcel, parcel.assignExternalReference(reference, T0.plusSeconds(2)));
    }

    @Test
    void lifecycleTransitionsAreExplicitAndRevisioned() {
        var recorded = LandParcel.record(TENANT, LandParcelId.generate(), T0);
        var active = recorded.activate(T0.plusSeconds(1));
        var retired = active.retire(T0.plusSeconds(2));

        assertEquals(ParcelStatus.RECORDED, recorded.status());
        assertEquals(ParcelStatus.ACTIVE, active.status());
        assertEquals(ParcelStatus.RETIRED, retired.status());
        assertEquals(1, recorded.revision());
        assertEquals(2, active.revision());
        assertEquals(3, retired.revision());
    }

    @Test
    void rejectsInvalidTransitionsAndMutationAfterRetirement() {
        var recorded = LandParcel.record(TENANT, LandParcelId.generate(), T0);
        assertThrows(IllegalStateException.class, () -> recorded.retire(T0.plusSeconds(1)));

        var active = recorded.activate(T0.plusSeconds(1));
        var retired = active.retire(T0.plusSeconds(2));
        assertThrows(IllegalStateException.class, () -> retired.activate(T0.plusSeconds(3)));
        assertThrows(IllegalStateException.class, () -> retired.assignExternalReference(
                new ExternalParcelReference("r", "j", "a", "P-1"), T0.plusSeconds(3)));
    }

    @Test
    void supersedingIsDistinctFromRetirementAndTerminal() {
        var active = LandParcel.record(TENANT, LandParcelId.generate(), T0).activate(T0.plusSeconds(1));
        var superseded = active.supersede(T0.plusSeconds(2));

        assertEquals(ParcelStatus.ACTIVE, active.status());
        assertEquals(ParcelStatus.SUPERSEDED, superseded.status());
        assertEquals(3, superseded.revision());
        assertThrows(IllegalStateException.class, () -> superseded.activate(T0.plusSeconds(3)));
        assertThrows(IllegalStateException.class, () -> superseded.retire(T0.plusSeconds(3)));
        assertThrows(IllegalStateException.class, () -> superseded.assignExternalReference(
                new ExternalParcelReference("r", "j", "a", "P-1"), T0.plusSeconds(3)));
    }

    @Test
    void rejectsTimeRegressionAndInvalidRevision() {
        assertThrows(IllegalArgumentException.class, () -> new LandParcel(
                TENANT, LandParcelId.generate(), ParcelStatus.RECORDED, 1,
                java.util.Optional.empty(), T0, T0.minusSeconds(1)));

        var parcel = LandParcel.record(TENANT, LandParcelId.generate(), T0);
        assertThrows(IllegalArgumentException.class, () -> parcel.activate(T0.minusSeconds(1)));
        assertThrows(IllegalArgumentException.class, () -> new LandParcel(
                TENANT, LandParcelId.generate(), ParcelStatus.RECORDED, 0,
                java.util.Optional.empty(), T0, T0));
    }

    @Test
    void rejectsNullTenantAndIdentity() {
        assertThrows(NullPointerException.class, () -> LandParcel.record(null, LandParcelId.generate(), T0));
        assertThrows(NullPointerException.class, () -> LandParcel.record(TENANT, null, T0));
    }

    @Test
    void sameParcelIdentityCanNeverEraseTenantScope() {
        var id = LandParcelId.generate();
        var otherTenant = TenantId.generate();

        var first = LandParcel.record(TENANT, id, T0);
        var second = LandParcel.record(otherTenant, id, T0);

        assertEquals(id, first.id());
        assertEquals(id, second.id());
        org.junit.jupiter.api.Assertions.assertNotEquals(first.tenantId(), second.tenantId());
    }
}
