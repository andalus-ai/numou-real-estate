# ADR-005: PostgreSQL Parcel Transformation Persistence

- **Status:** Accepted for the first PostgreSQL adapter implementation; operational migration orchestration remains host-owned.
- **Date:** 2026-12-28
- **Related:** [ADR-002](ADR-002-LAND-PARCEL-AGGREGATE.md), [ADR-003](ADR-003-PARCEL-GEOMETRY-AND-AREA.md), [ADR-004](ADR-004-PARCEL-SUBDIVISION-AND-AMALGAMATION.md), [ADR-006](ADR-006-TRANSACTIONAL-OUTBOX-DELIVERY.md)

## Context

The application transformation use case requires atomic persistence of source parcel revisions, successor parcel records, immutable lineage, an idempotency receipt and an outbox event. The adapter must preserve tenant boundaries and optimistic concurrency without placing SQL or database concerns in domain/application modules.

## Decision

1. **PostgreSQL is the first persistence adapter.** The adapter accepts a host-managed `DataSource`; it does not create a connection pool or own deployment credentials.
2. **Tenant-scoped identities are composite keys.** Parcel and lineage primary keys include `tenant_id`. All parcel reads, writes, lineage membership relations and idempotency lookups include tenant scope. Composite foreign keys prevent lineage membership from crossing tenants.
3. **Optimistic concurrency is compare-and-set.** Parcel updates match `tenant_id`, `parcel_id` and expected revision. Exactly one affected row is required.
4. **Idempotency is serialized per tenant/key.** A PostgreSQL transaction-scoped advisory lock is acquired before reading the receipt. A unique `(tenant_id, idempotency_key)` constraint remains the database correctness backstop. The request fingerprint is stored with the receipt.
5. **Lineage is append-only.** Lineage metadata and ordered source/successor membership rows are inserted, not updated. Foreign keys retain references to parcel identities.
6. **The outbox is transactional.** The versioned event payload is inserted on the same JDBC connection and transaction as parcel changes and lineage. Broker delivery is not performed inside this transaction.
7. **Migrations are forward-only.** The first schema is `V1__parcel_transformation_persistence.sql`. The host deployment must apply migrations before enabling the adapter. This module does not yet bundle Flyway or an automatic migration runner.
8. **Idrisi remains the spatial platform.** The Real Estate persistence schema deliberately contains no PostGIS geometry, spatial indexes or geometry blobs. Parcel geometry integration is governed by ADR-003 and uses the Numou Geo Idrisi SDK/client boundary when the required public contract is available.

## Transaction behavior

The adapter executes the SPI callback using one JDBC connection with auto-commit disabled. Any application/runtime failure rolls back. SQL/commit failures are surfaced as adapter exceptions and the connection is closed. A host must configure an appropriately sized PostgreSQL pool and use a migration identity separate from the runtime identity.

The same-key advisory lock allows concurrent identical retries to observe the first committed receipt and return its original lineage. Different payloads under that key are rejected by the application fingerprint check. Unique constraints protect against identity collisions and bypasses.

## Consequences and limitations

- PostgreSQL-specific locking and SQL are isolated in the adapter.
- The outbox dispatcher now claims bounded batches with PostgreSQL `FOR UPDATE SKIP LOCKED`, uses expiring leases plus fencing tokens, publishes outside the parcel transaction, applies capped exponential retry, dead-letters after a configured attempt limit, and supports explicit operator redrive. Delivery is at-least-once, not exactly-once; downstream consumers must deduplicate by event ID. Broker-specific publishing remains an injected adapter. Metrics, retention/compaction and production alerting remain host-operational concerns.
- The adapter persists the outbox and exposes a broker-neutral publisher port; the host supplies the concrete broker publisher and schedules dispatcher invocations.
- Migration execution is tested by the adapter integration test against PostgreSQL, but production migration orchestration and rollback/restore runbooks remain host deployment responsibilities.
- The adapter does not yet implement broader parcel query/search APIs or a general repository.
- Database-level row-level security is not enabled by V1–V4. Application tenant predicates and composite keys remain mandatory. RLS requires a separately reviewed design that propagates trusted tenant context through every transaction and safely handles pooled connections; do not enable it as a database-only toggle. The deployment least-privilege, audit, backup and retention baseline is documented in [POSTGRES-OUTBOX-SECURITY-AND-RETENTION](../operations/POSTGRES-OUTBOX-SECURITY-AND-RETENTION.md).

## Verification

The repository CI starts PostgreSQL 16 and runs the domain, SPI, application and adapter test modules. Adapter tests execute the migration and verify transformation persistence, idempotent retry, payload conflict, tenant isolation and rollback on lineage uniqueness failure.

## Acceptance criteria for production readiness

- CI proves the adapter integration suite passes on the supported PostgreSQL version.
- Host deployment applies migrations before adapter startup, with a migration identity separate from the least-privilege runtime identity; see the [PostgreSQL security and retention runbook](../operations/POSTGRES-OUTBOX-SECURITY-AND-RETENTION.md).
- Outbox dispatcher uses SKIP LOCKED, lease fencing, bounded retry, dead-letter/redrive and at-least-once semantics; host adds broker integration, metrics, alerting and retention.
- Database backup/restore and migration recovery procedures are documented and exercised.
- Tenant isolation and concurrent same-key behavior are tested under parallel load.
- Runtime configuration, pool sizing, statement timeouts and transaction timeouts are documented.


## Trusted tenant database context

Parcel transformation transactions require the host-supplied `TrustedTenantContext`. The host implementation must resolve the tenant from authenticated request or explicitly propagated execution context; caller-controlled request fields and message payloads are not trusted sources. The adapter sets PostgreSQL `app.tenant_id` using transaction-local `set_config('app.tenant_id', value, true)` before executing work and rejects explicit tenant arguments that do not equal that trusted tenant. Transaction-local scope prevents context leakage through pooled connections. This is a prerequisite and compatibility boundary for future RLS policies, not an assertion that RLS is enabled. Outbox dispatch, operator redrive/read, and aggregate operational reads require separate tenant/system-worker context designs before RLS can be enabled.
