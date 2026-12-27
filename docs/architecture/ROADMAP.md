# Numou Real Estate Roadmap

Status: proposed sequencing; implementation status is stated only where backed by committed code and CI evidence.

## M0 — Repository and boundary baseline
- Establish repository guidance, ownership, domain boundaries, and architecture decisions.
- Audit Asset, Project, Construction, Development, Marketplace, Rent, Document, Finance, CRM, and Security contracts.
- Record unresolved artifact/publication and dependency constraints.
- Acceptance: approved boundary matrix; no duplicate canonical owners; documented dependency direction.

## M1 — Domain vocabulary and identity
- Define typed IDs and core property/parcel/building/unit vocabulary.
- Decide aggregate boundaries, revision semantics, and relationship cardinalities.
- Define jurisdiction-neutral measurement and address/location references by consuming canonical contracts.
- Acceptance: domain decision records and invariant-focused tests.

## M2 — Property lifecycle and evidence
- Implement registration, classification, status transitions, revision history, and evidence references.
- Separate evidence receipt, verification, legal review, and operational inspection.
- Acceptance: tenant-isolated persistence, optimistic concurrency, immutable evidence references, audit and outbox tests.

## M3 — Property composition and interests
- Model parcel/building/unit relationships, subdivision/amalgamation and historical revisions.
- Represent distinct property interests without asserting legal conclusions.
- Acceptance: invariant and concurrency tests for composition/revision operations.

## M4 — Cross-capability contracts
- Integrate Asset, Document, Project, Development, Construction, Rent, and Marketplace through public versioned contracts.
- Add authoritative revalidation and idempotent event consumers.
- Acceptance: contract compatibility and adapter conformance tests.

## M5 — Jurisdictional profiles and operational readiness
- Add optional jurisdictional extensions and external registry/valuation adapters.
- Add operational metrics, security review, migration runbooks, and clean consumer build evidence.
- Acceptance: profile isolation tests, documented limitations, and production-readiness evidence.

## M1 implementation checkpoint — Land Parcel

The first Land Parcel domain increment is committed:
- tenant-scoped immutable `LandParcel` record;
- distinct `LandParcelId`;
- operational lifecycle `RECORDED` → `ACTIVE` → `RETIRED`;
- namespace-aware external parcel reference;
- monotonic domain revision and caller-supplied timestamps;
- invariant-focused domain tests.

See [ADR-002](ADR-002-LAND-PARCEL-AGGREGATE.md). This remains domain-only: no persistence, API, outbox, legal-title verification, or cross-service integration is claimed.

## M1 architecture checkpoint — Geometry and measurement boundary

[ADR-003](ADR-003-PARCEL-GEOMETRY-AND-AREA.md) records the audit of Geo and Foundation:
- Geo currently has WGS84 points, bounds, distance/grid primitives and a precision-5 polyline codec, but no topology-aware parcel polygon contract.
- Foundation already owns `Quantity(BigDecimal, Unit)`; Real Estate must consume it rather than define a duplicate.
- Parcel polygon implementation and area calculation are deliberately deferred until CRS, topology, precision, validity, provenance and measurement semantics are supported by canonical contracts.

This is an accepted boundary decision, not a completed geometry feature.
