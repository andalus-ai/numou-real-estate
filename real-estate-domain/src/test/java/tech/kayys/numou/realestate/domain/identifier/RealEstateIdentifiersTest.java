package tech.kayys.numou.realestate.domain.identifier;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RealEstateIdentifiersTest {

    @Test
    void eachSubjectTypeHasAStableDistinctIdentifierType() {
        UUID value = UUID.fromString("6f4d1f9c-47d8-4d76-9b4f-3c4f24d9b123");

        LandParcelId parcelId = LandParcelId.of(value);
        BuildingId buildingId = BuildingId.of(value);
        PropertyUnitId unitId = PropertyUnitId.of(value);

        assertEquals(value, parcelId.value());
        assertEquals(value, buildingId.value());
        assertEquals(value, unitId.value());
        assertNotEquals(parcelId.getClass(), buildingId.getClass());
        assertNotEquals(buildingId.getClass(), unitId.getClass());
    }

    @Test
    void generatedIdentifiersAreNonNullAndIndependent() {
        assertNotEquals(LandParcelId.generate(), LandParcelId.generate());
        assertNotEquals(BuildingId.generate(), BuildingId.generate());
        assertNotEquals(PropertyUnitId.generate(), PropertyUnitId.generate());
    }

    @Test
    void nullIdentifiersAreRejected() {
        assertThrows(NullPointerException.class, () -> new LandParcelId(null));
        assertThrows(NullPointerException.class, () -> new BuildingId(null));
        assertThrows(NullPointerException.class, () -> new PropertyUnitId(null));
    }

    @Test
    void stringRepresentationsRoundTrip() {
        UUID value = UUID.fromString("6f4d1f9c-47d8-4d76-9b4f-3c4f24d9b123");
        assertEquals(value, LandParcelId.fromString(value.toString()).value());
        assertEquals(value, BuildingId.fromString(value.toString()).value());
        assertEquals(value, PropertyUnitId.fromString(value.toString()).value());
    }
}
