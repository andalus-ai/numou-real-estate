# ADR-001: Real Estate Identity and Asset Boundary

- **Status:** Accepted as the initial domain boundary decision; revisit only with new evidence and a documented ADR.
- **Date:** 2026-12-27
- **Decision owners:** Numou Real Estate; cross-capability contracts require review by Asset and Core owners.

## Context

The Real Estate capability needs stable identities for land parcels, buildings and separately identifiable units. The existing Asset capability already owns a generic Asset aggregate with its own identity, lifecycle, location, custody and classification. Creating a second generic asset registry inside Real Estate would duplicate behavior and make ownership ambiguous.

At the same time, a generic Asset cannot represent all real-estate semantics. A parcel may exist without a building or capitalization record; a building may span more than one parcel; unit decomposition and cadastral/legal relationships are jurisdiction-dependent; and property interests are not equivalent to operational custody.

## Decision

1. **Real Estate owns property-specific subject identity and semantics.** The initial subject types are Land Parcel, Building and Property Unit. Each receives a distinct typed identifier. These are not interchangeable with generic Asset IDs.
2. **Do not introduce a universal Property aggregate in M1.** "Property" remains a useful umbrella term and API grouping concept, but parcel, building and unit lifecycles have different invariants. Aggregate roots will be selected separately after relationship and revision invariants are specified.
3. **Asset remains the canonical owner of generic asset lifecycle.** A real-estate subject may have an optional, explicit reference to a generic Asset when the organization chooses to manage/capitalize it as an asset. The reference is not mandatory and does not transfer ownership of either lifecycle.
4. **No shadow asset behavior.** Real Estate must not implement generic custody, generic asset disposal, generic asset accounting, depreciation or generic maintenance as a parallel Asset implementation. Property-specific condition, composition, interest and legal/registry evidence remain Real Estate concerns.
5. **Relationships are explicit and revisioned.** A building may relate to multiple parcels; a parcel may relate to multiple buildings subject to the relevant jurisdiction/profile. A property unit may be related to a building through a versioned composition relationship. Subdivision, amalgamation, boundary changes and unit reconfiguration must preserve historical revisions.
6. **Interests are not custody.** Ownership, leasehold, easement, mortgage, beneficial/economic interest, possession, management and operational access are distinct relationship types. Real Estate records sourced references and evidence; it does not independently certify title or make a legal determination.
7. **External identity remains external.** Party/person/organization IDs come from Identity. Document IDs and immutable document versions come from Document. Finance IDs and Money values come from Finance/Foundation. Cross-capability links use public contracts only.

## Consequences

- M1 can safely establish typed IDs without creating a speculative generic Property aggregate.
- Asset integration is optional and one-way through a stable reference/contract; no database sharing.
- Real Estate domain tests must cover identifier type separation and later relationship invariants.
- Legal and cadastral identifiers are jurisdiction-specific external identifiers, not substitutes for internal stable IDs.
- No country-specific title, parcel or strata model is mandatory in the core domain.

## Deferred decisions

- Aggregate boundaries and transaction scope for parcel, building, unit and property-interest changes.
- Exact temporal model for legal/physical revisions and effective dates.
- Cross-jurisdiction parcel/building/unit composition constraints.
- Public Asset-to-Real-Estate reference contract and event ownership.
- Whether authoritative property availability is projected here or delegated to Rent/Marketplace/Development.
