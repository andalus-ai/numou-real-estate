package tech.kayys.numou.realestate.domain.parcel;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExternalParcelReferenceTest {

    @Test
    void preservesNamespaceAndIdentifier() {
        var reference = new ExternalParcelReference(
                "cadastre-v1", "jurisdiction-x", "land-registry", "  PARCEL-001  "
        );

        assertEquals("cadastre-v1", reference.scheme());
        assertEquals("jurisdiction-x", reference.jurisdiction());
        assertEquals("land-registry", reference.issuingAuthority());
        assertEquals("PARCEL-001", reference.identifier());
    }

    @Test
    void rejectsMissingOrBlankNamespaceParts() {
        assertThrows(NullPointerException.class,
                () -> new ExternalParcelReference(null, "j", "a", "i"));
        assertThrows(IllegalArgumentException.class,
                () -> new ExternalParcelReference(" ", "j", "a", "i"));
        assertThrows(IllegalArgumentException.class,
                () -> new ExternalParcelReference("s", "j", "a", " "));
    }
}
