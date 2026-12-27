package tech.kayys.numou.realestate.domain.parcel;

import tech.kayys.numou.foundation.domain.valueobject.ValueObject;

import java.util.Objects;

/**
 * An externally issued identifier asserted for a parcel.
 *
 * <p>This value records the namespace and issuing authority so identifiers
 * from different registries cannot be confused. It does not establish that
 * the reference is authentic, current, unique, or legally authoritative.</p>
 */
public record ExternalParcelReference(
        String scheme,
        String jurisdiction,
        String issuingAuthority,
        String identifier
) implements ValueObject {

    public ExternalParcelReference {
        scheme = requireText(scheme, "scheme");
        jurisdiction = requireText(jurisdiction, "jurisdiction");
        issuingAuthority = requireText(issuingAuthority, "issuingAuthority");
        identifier = requireText(identifier, "identifier");
    }

    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field + " cannot be null");
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(field + " cannot be blank");
        }
        return normalized;
    }
}
