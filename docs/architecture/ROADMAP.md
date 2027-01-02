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

### Land Parcel domain increment
- Tenant-scoped immutable `LandParcel` record with distinct `LandParcelId`.
- Operational lifecycle `RECORDED` → `ACTIVE` → `RETIRED`.
- Namespace-aware external parcel reference, monotonic domain revision and caller-supplied timestamps.
- Invariant-focused tests. See [ADR-002](ADR-002-LAND-PARCEL-AGGREGATE.md).

### Geometry and measurement boundary
[ADR-003](ADR-003-PARCEL-GEOMETRY-AND-AREA.md) records Idrisi as the strategic geospatial platform and Foundation as the owner of `Quantity`/`Unit`. Numou Geo remains the supported Numou-facing Idrisi SDK/client layer. Real Estate should integrate through its versioned client contracts where available; parcel-boundary integration awaits a suitable published contract. Real Estate retains parcel-specific provenance and geometry-to-parcel-revision associations; it must not create spatial storage or a competing geometry model.

### Parcel lineage domain increment
- Immutable `ParcelLineage` record with typed operation identity, tenant scope, source/successor parcel IDs, effective/recorded timestamps and optional authority reference.
- Subdivision: one source, at least two successors.
- Amalgamation: at least two sources, one successor.
- Duplicate/overlapping identities and invalid cardinalities are rejected.
- Invariant-focused unit tests.
- See [ADR-004](ADR-004-PARCEL-SUBDIVISION-AND-AMALGAMATION.md).

The application use case now coordinates source supersession, active successor creation, expected-revision checks, tenant-scoped idempotency and a versioned outbox contract. See [ADR-004](ADR-004-PARCEL-SUBDIVISION-AND-AMALGAMATION.md).

### PostgreSQL persistence increment
- PostgreSQL schema for parcels, immutable lineage membership, tenant-scoped idempotency receipts and transactional outbox.
- JDBC unit-of-work adapter with tenant-scoped reads, transaction-scoped idempotency locking, optimistic compare-and-set updates and rollback behavior.
- PostgreSQL integration tests execute the migration and verify persistence, retries, payload conflicts, tenant isolation and rollback.
- PostgreSQL outbox dispatcher supports bounded SKIP LOCKED claims, expiring fenced leases, capped retry and dead-lettering. Audited operator redrive now has an authorization-first application use case, tenant-scoped atomic state/audit persistence, immutable metadata-only receipts and idempotent replay protection. A provider-neutral read model exposes aggregate pending/ready/leased/expired/dead-letter/published counts and oldest-event ages; hosts own metric export, alert thresholds, scheduling and retention. Tenant-scoped operator inspection now exposes bounded keyset-paginated dead-letter metadata and immutable redrive history behind authorization-first application use cases; payloads and raw error text are excluded. V4 adds tenant/time/event keyset indexes for dead-letter and audit-history reads. A PostgreSQL deployment runbook now defines separate migration/runtime identities, narrow grants, audit protection, backup/restore and retention; RLS remains deliberately deferred until trusted tenant session context is supported across all pooled transactions. Delivery is at-least-once. See [ADR-006](ADR-006-TRANSACTIONAL-OUTBOX-DELIVERY.md).

## M2 — Property lifecycle and evidence
- Implement registration, classification, status transitions, revision history, and evidence references.
- Separate evidence receipt, verification, legal review, and operational inspection.
- Acceptance: tenant-isolated persistence, optimistic concurrency, immutable evidence references, audit and outbox tests.

## M3 — Property composition and interests
- Model parcel/building/unit relationships, subdivision/amalgamation workflows and historical revisions.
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


### Trusted tenant database context rollout

- [x] Require a host-supplied trusted tenant context for PostgreSQL parcel transformation transactions.
- [x] Set `app.tenant_id` transaction-locally and reject mismatched tenant arguments.
- [x] Extend trusted tenant context and transaction-local `app.tenant_id` to operator redrive and tenant-scoped inspection operations.
- [x] Require system-worker capability checks and verify a dedicated PostgreSQL worker login role for cross-tenant outbox dispatch and aggregate health reads.
- [ ] Provision/verify production worker-role grants and a separate worker DataSource; add pooled-connection context-leakage tests.
- [ ] Design database-verifiable tenant identity for RLS; a caller-set custom GUC alone is insufficient. Add role/RLS integration tests before enabling RLS.
