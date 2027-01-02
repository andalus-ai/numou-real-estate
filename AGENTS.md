# Numou Real Estate — Agent and Contributor Guidance

## Before changing code
1. Read this file, the README, and the architecture documents under `docs/architecture/`.
2. Inspect the current source, tests, migrations, public contracts, and consumer dependencies before proposing changes.
3. Check canonical Numou ownership and existing capabilities before introducing a model or dependency.
4. Record cross-capability boundary changes as ADRs; update the roadmap and compatibility evidence.

## Domain boundaries
- Own real-estate-specific concepts and invariants; do not become a generic asset, project, marketplace, rental, CRM, finance, identity, or document platform.
- Party/person/organization identity and authentication principals remain with their canonical owners.
- Generic asset lifecycle and accounting remain with Asset/Finance. Property-specific structure and lifecycle remain here.
- Generic project lifecycle remains with Project. Development lifecycle remains with Development. Construction execution remains with Construction.
- Listings, search projections, demand, matching, offers, and checkout orchestration remain with Marketplace.
- Rental contracts and rental lifecycle remain with Rent.
- Document owns document identity, immutable versions, binary storage, and evidence-link lifecycle. Store stable references; do not copy document content or claim legal validity.
- Do not store authoritative money, balances, payment state, or ledger entries here. Use Finance contracts.
- Never infer ownership, title validity, encumbrances, zoning compliance, permit validity, or legal readiness from uploaded metadata alone. Model evidence, verification authority, status, jurisdiction, and effective time explicitly.

## Domain identity and asset boundary
- Follow [ADR-001](docs/architecture/ADR-001-REAL-ESTATE-IDENTITY-BOUNDARIES.md): LandParcel, Building and PropertyUnit have distinct typed identities; do not introduce a generic Property aggregate without a new invariant-based ADR.
- Internal UUIDs are not cadastral/registry identifiers. Model external identifiers with issuer, jurisdiction, validity and provenance.
- Generic Asset identity/lifecycle remains Asset-owned. A real-estate subject may have an optional explicit Asset reference; never duplicate custody, generic disposal, depreciation or asset accounting.
- Do not treat operational custody or possession as legal ownership. Property interests, management, access and occupancy are distinct.

## Geospatial ownership
- Idrisi (https://github.com/andalus-ai/idrisi) is the strategic geospatial platform and owns geometry processing, CRS, spatial indexing, geocoding, routing, maps/tiles and spatial data delivery.
- Numou Geo remains the supported Numou-facing Idrisi SDK/client layer; do not deprecate or remove it. Keep its public client contracts stable and versioned.
- Integrate with Idrisi through Numou Geo where its client contract supports the required capability. Do not access Idrisi's database directly or import its internal Rust crates.
- Real Estate owns parcel-specific geometry references, evidence provenance, review state and parcel-revision association; it does not own geometry engines or spatial storage.
- Geometry does not establish legal title, cadastral acceptance or survey authority. Foundation remains the owner of generic Quantity and Unit.

## Modeling and reliability
- Use typed identifiers, explicit units/measurement semantics, bounded contexts, and state transitions that preserve invariants.
- Model parcels, buildings, units, and property components as distinct concepts; do not assume every property is a building or every building has saleable units.
- Support subdivisions, amalgamations, parent/child parcels, unit composition, and historical revisions without destructive overwrites.
- Keep legal ownership and beneficial/economic interests distinct from operational possession, management, listing, and availability.
- Preserve provenance, effective dates, source authority, revision history, and immutable evidence references.
- Enforce tenant scope in every read/write/query, relationship, uniqueness constraint, and asynchronous handler. Never trust caller-supplied tenant or actor IDs.
- Use idempotency with payload-conflict detection, optimistic concurrency, transactional outbox/inbox, and reconciliation for cross-capability side effects.
- Do not claim distributed atomicity across repositories or services.
- Keep jurisdiction-specific rules optional, versioned, and explicit. Conventional real-estate use must work without Indonesia-specific, religious, or other jurisdiction-specific configuration.
- Sharia-related governance is an optional policy/profile integration, not a mandatory Real Estate domain dependency.

## Engineering
- Preserve domain -> application -> ports/SPI -> adapters dependency direction.
- Keep framework, SQL, persistence entities, brokers, and vendor SDKs out of domain/application contracts.
- Use forward-only PostgreSQL migrations under the adapter's versioned migration resources; never edit a migration already applied in a shared environment. Follow [the PostgreSQL outbox security and retention runbook](docs/operations/POSTGRES-OUTBOX-SECURITY-AND-RETENTION.md) for runtime/migration role separation, audit protection, backup/restore and retention.
- Keep PostgreSQL-specific locking, SQL and row mapping inside adapters. Application/domain code must use SPI contracts only. Tenant-bound PostgreSQL adapters must require `TrustedTenantContext` supplied by the host from authenticated execution context; never derive it from request/message data. Set `app.tenant_id` with transaction-local `set_config(..., true)` and reject every operation whose explicit TenantId differs. Parcel transformation and tenant-scoped outbox operator adapters use this contract. Cross-tenant outbox dispatch and aggregate health reads must use `SystemWorkerContext`, require explicit capabilities, and verify a dedicated least-privilege PostgreSQL login role via `current_user`; configure a separate worker DataSource. The tenant GUC is context propagation, not a cryptographic identity proof. Do not enable RLS until every adapter path has an explicit tenant or narrowly authorized system-worker context and pooled-connection isolation is tested.
- Parcel and lineage persistence must use tenant-scoped composite keys and foreign keys; updates must compare expected revisions.
- Persist idempotency receipts and outbox events in the same transaction as the parcel transformation. Do not publish directly to a broker from the application transaction. Dispatch committed events with bounded claims, lease fencing, capped retries and explicit dead-letter/redrive; delivery is at-least-once and consumers deduplicate by event ID.
- Idrisi is the strategic geospatial platform; Numou Geo remains its Numou-facing SDK/client. Keep SDK usage in adapters and never access Idrisi's database directly.
- Add domain, application, adapter, tenant-isolation, concurrency, idempotency, and migration tests appropriate to each change.
- Run affected tests and the supported repository reactor. Report exact commands and actual outcomes; never claim unexecuted tests passed.
- Do not silently weaken tests, security, tenant isolation, or invariants to obtain a green build.
- Do not merge PRs or make destructive changes without explicit authorization.
