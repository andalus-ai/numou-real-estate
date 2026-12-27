# ADR-004: Parcel Subdivision and Amalgamation Lineage

- **Status:** Accepted for the first domain representation.
- **Date:** 2026-12-28
- **Related:** [ADR-002](ADR-002-LAND-PARCEL-AGGREGATE.md), [ADR-003](ADR-003-PARCEL-GEOMETRY-AND-AREA.md)

## Context

A parcel may be split into multiple successor parcels or multiple source parcels may be combined into one successor. These are identity and historical relationships, not ordinary edits to a parcel record. A geometry update alone cannot reliably establish that a legal or cadastral subdivision/amalgamation occurred.

## Decision

1. Represent each asserted transformation as an immutable `ParcelLineage` record with a stable `ParcelLineageId`, tenant, operation type, source parcel IDs, successor parcel IDs, effective time, recorded time and optional authority reference.
2. A subdivision has exactly one source and at least two successors.
3. An amalgamation has at least two sources and exactly one successor.
4. Source IDs and successor IDs must be unique within their respective sets, and no parcel may appear on both sides of one operation.
5. The record snapshots its identifier lists and is immutable. Corrections are represented by a later, explicitly linked correction/supersession model; they must not rewrite historical operations.
6. `effectiveAt` records when the asserted transformation takes effect in the domain's temporal model; `recordedAt` records when this system recorded it. This first increment requires recorded time not to precede effective time. Backdated corrections require a future explicit policy rather than silently relaxing this invariant.
7. The optional authority reference is provenance only. It is not proof of approval, registration, legal validity or authenticity.
8. The lineage record does not itself retire source parcels, activate successors, validate geometry, calculate area, or call an external registry. Those coordinated changes require an application workflow with tenant-scoped loads, concurrency checks, evidence validation and an auditable transaction/outbox design.
9. Application and repository adapters must verify that every source and successor exists in the same tenant and is in an eligible state. The domain record cannot establish this because it receives stable identifiers rather than loaded aggregates.
10. Geometry and cadastral/legal approvals remain separate. Idrisi owns geospatial platform capabilities; Real Estate owns parcel-specific lineage and provenance; jurisdictional authorities remain authoritative for legal registration.

## Application workflow

The first execution boundary is implemented in the application layer with a `ParcelTransformationUnitOfWork` SPI port:

- The tenant identifier supplied to the use case must come from authenticated tenant context, never an untrusted request-body field.
- The request supplies expected revisions for every source parcel. Every source must resolve in that tenant, match its expected revision, and be operationally `ACTIVE`.
- Successor IDs must not already exist in that tenant. Successor records are created as `ACTIVE`; source records transition to the distinct terminal `SUPERSEDED` status.
- Source revisions are updated with compare-and-set semantics. New successors, immutable lineage, tenant-scoped idempotency receipt and version-1 outbox event are committed through one unit-of-work transaction.
- A retry with the same tenant-scoped idempotency key and identical request fingerprint returns the original lineage without repeating writes. Reuse with a different payload fails.
- The SPI contract requires a single transaction and rollback on failure. The actual database adapter must implement and integration-test these guarantees before production use.

This workflow is synchronous within one persistence transaction. It does not call registry services or publish directly to a broker; outbox delivery is a separate adapter/worker concern.

## Consequences and current limitations

- The domain can safely represent the shape of a subdivision or amalgamation claim without claiming that the operation has been completed by an authority.
- Tenant ID is carried on the record, but tenant authorization and cross-aggregate tenant consistency are application/repository responsibilities.
- This is not yet a full temporal graph: no parent-child query model, supersession chain, effective-time overlap detection, or transaction-time history store is implemented.
- The application use case, SPI transaction contract, tenant-scoped idempotency fingerprint, expected-revision checks and versioned outbox payload are represented in code. No concrete database adapter or migration exists yet; atomicity remains a contract until an adapter proves it with integration tests.

## Acceptance criteria for the next increment

- Define the application command/use-case boundary for registering a lineage operation.
- Enforce same-tenant source/successor resolution and eligible parcel states under optimistic concurrency.
- Define idempotency and uniqueness semantics for external authority references.
- Persist immutable lineage and parcel revision changes transactionally, with outbox publication.
- Add adapter integration tests for duplicate submissions, cross-tenant IDs, concurrent transformations and rollback.
