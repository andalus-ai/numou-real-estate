# ADR-002: Land Parcel Aggregate and Operational Lifecycle

- **Status:** Accepted for the initial domain foundation.
- **Date:** 2026-12-28
- **Related:** [ADR-001](ADR-001-REAL-ESTATE-IDENTITY-BOUNDARIES.md)

## Context

Real Estate needs an independently identifiable parcel record, but must not treat an internal record as proof of cadastral registration, legal title, physical possession, planning compliance or land-use approval. External registry identifiers vary by scheme and jurisdiction. A parcel's legal and physical history must not be overwritten when its current operational status changes.

## Decision

1. **LandParcel is the initial aggregate root.** It is tenant-scoped and identified by `LandParcelId`. It is not a generic Asset and is not a universal Property aggregate.
2. **Operational lifecycle is deliberately narrow.** `RECORDED`, `ACTIVE`, `SUPERSEDED` and `RETIRED` describe the state of the Real Estate record only. They do not represent title validity, registry acceptance, legal ownership, possession, zoning, permit or development readiness.
3. **Every state-changing operation creates a new domain revision.** Revision starts at one and increments exactly once for a meaningful state change. Reassigning an identical external reference is an aggregate-level no-op. Revision overflow fails rather than wrapping.
4. **External references preserve their namespace.** Scheme, jurisdiction, issuing authority and identifier are all required. A reference is an asserted identifier only; it is not verified merely because it is stored. Registry-specific uniqueness must be enforced by an application/repository contract scoped to tenant and namespace.
5. **Supersession and retirement are distinct terminal states.** `SUPERSEDED` means the record has been replaced by an explicitly recorded parcel lineage operation; `RETIRED` means an independent operational retirement. Neither implies a legal conclusion. Both are terminal in this initial lifecycle. A correction/reactivation policy requires a separate decision and explicit history model.
6. **Time is supplied by the application boundary.** Domain methods require an occurrence timestamp and reject time regression relative to the aggregate's last update. The domain does not call the system clock.
7. **Tenant identity is part of the aggregate.** The application and persistence layers must additionally enforce authenticated tenant scope on every load, query, write, uniqueness check and event. A tenant ID supplied in a request body is not an authorization decision.
8. **Geometry and measurements are deferred.** Geo currently exposes points, bounds, distance and grid primitives, not a topology-aware parcel polygon contract. This increment does not invent polygon validity, area calculation, boundary precision or cadastral topology. Parcel boundary and area will be designed after auditing spatial, measurement and registry requirements.
9. **No external side effects occur in the domain.** Document evidence, identity/party relationships, Asset association, outbox events and persistence concurrency belong to application/SPI/adapter contracts and later milestones.

## Consequences

- The aggregate is framework-neutral and depends only on canonical Numou Foundation identifiers and tenant identity.
- A stored external reference is not proof of ownership or registry authenticity.
- Optimistic persistence versioning remains distinct from this domain revision and must be enforced by the repository adapter.
- Cross-tenant uniqueness and access isolation cannot be guaranteed by the aggregate alone; they require application and database constraints.
- Subdivision, amalgamation, boundary changes and parcel lineage remain unimplemented until their transaction and historical invariants are specified.

## Deferred decisions

- Parcel geometry representation, topology validation, CRS and precision policy.
- Area/measurement units, conversion and rounding rules.
- Parcel lineage graph for subdivision, amalgamation and correction.
- Effective-time and transaction-time history model.
- External reference verification and evidence contracts.
- Repository port, persistence mapping, unique constraints and optimistic concurrency.
- Domain/integration event contracts and outbox ownership.
