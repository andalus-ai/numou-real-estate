# ADR-006: Transactional Outbox Delivery

- **Status:** Accepted
- **Date:** 2026-12-28
- **Related:** [ADR-005](ADR-005-POSTGRES-PARCEL-TRANSFORMATION-PERSISTENCE.md)

## Context

Parcel transformations write a versioned event into PostgreSQL in the same transaction as parcel state, lineage and idempotency receipts. Durable storage alone does not deliver events to other Numou capabilities. Delivery must survive process crashes, concurrent workers, transient broker failures and poison messages without coupling a broker call to the parcel transaction.

A repository/catalog search did not identify a stable shared Numou outbox delivery contract to consume. The first implementation therefore keeps its narrow SPI in Real Estate; it does not introduce a competing global messaging framework. If Numou Core later publishes a canonical outbox contract, this adapter can be aligned through an explicit compatibility decision.

## Decision

1. **At-least-once delivery.** A worker publishes an event and then acknowledges it. A crash after broker acceptance but before database acknowledgement can cause redelivery. Publishers and consumers must use the stable eventId as an idempotency/deduplication key. Exactly-once delivery is not claimed.
2. **Bounded batch claims.** PostgreSQL claims eligible events in a single statement using FOR UPDATE SKIP LOCKED, ordered by availability and occurrence time. A worker claims no more than its configured batch size.
3. **Expiring leases and fencing.** Every claim sets an owner, expiry and fresh random lease token. Acknowledge/retry mutations compare the token. A stale worker cannot acknowledge or reschedule an event after another worker has reclaimed it.
4. **Publish outside the parcel transaction.** The dispatcher calls an injected provider-neutral publisher after the claim transaction has committed. Broker/network latency never holds parcel aggregate locks or the original write transaction.
5. **Bounded retry.** Failed publish attempts are rescheduled using capped exponential backoff. The policy defines a maximum attempt count. The initial implementation is deterministic; hosts may add operational jitter at scheduling boundaries in a future compatible policy.
6. **Poison-event isolation.** An event that reaches the attempt limit is marked dead-lettered and excluded from normal claims. It remains durable for inspection and explicit operator-authorized redrive. Redrive resets attempts and makes the event eligible again; it does not create a new event identity.
7. **Audited operator recovery.** Redrive is exposed through an application use case. A host authorization port must approve the tenant/actor before persistence is called. The PostgreSQL operator store tenant-scopes the dead-letter update and commits it with an immutable audit receipt in one transaction. Receipts include actor, reason, event identity, request fingerprint and timestamp; idempotency-key hashes are stored instead of raw keys. Exact retries return the original receipt; key reuse with a different request is rejected. Ordinary operator results expose metadata only, never event payloads. Runtime database roles must not own the audit table or receive TRUNCATE privileges; UPDATE/DELETE are suppressed by append-only rules. The legacy low-level redrive method remains for compatibility and must not be exposed directly by host APIs.
9. **No hidden broker dependency.** Real Estate exposes OutboxEventPublisher; the host supplies the broker adapter and invokes the dispatcher from its scheduler/worker lifecycle.
10. **Bounded operator inspection.** Tenant-scoped dead-letter metadata and immutable redrive history are available through an authorization-first application use case. Both queries use keyset pagination, enforce a hard maximum page size of 100, support bounded time filters, and never select event payloads or raw error text. Dead-letter projections expose event/aggregate identity, type, schema version, occurrence time, attempts and dead-letter time. Redrive history exposes actor, reason, event identity, timestamp and the hashed idempotency key; it never exposes the raw key. The host resolves tenant/actor from trusted security context and supplies a separate inspection authorization port. There is no global/cross-tenant operator query.
11. **Indexed operator reads.** V4 adds partial tenant/occurrence/event indexes for dead-letter pages (including event-type filtering) and a tenant/redrive-time/event/hash index for audit history. These indexes support the bounded keyset query contracts without scanning unrelated tenants.\n12. **Database security and retention.** Runtime and migration identities are separate. The runtime identity must not own tables or have DDL, TRUNCATE or audit UPDATE/DELETE privileges. V3 append-only rules supplement, but do not replace, least-privilege grants. Audit evidence has no automatic expiry; event archival must respect its restrictive audit foreign key. V1–V4 do not enable RLS. Tenant-bound parcel and operator adapters now require trusted host tenant context, transaction-local context propagation and explicit tenant equality checks. Privileged dispatch/health operations require a separate host capability and dedicated PostgreSQL login role verified through `current_user`. Tenant predicates remain mandatory. A custom GUC alone is not a cryptographic tenant identity proof; future RLS must use a database-verifiable principal or protected context-establishment mechanism and pool-isolation tests. See [PostgreSQL security and retention runbook](../operations/POSTGRES-OUTBOX-SECURITY-AND-RETENTION.md).\n13. **Provider-neutral operational read model.** `OutboxOperationalReadStore` exposes aggregate-wide counts for pending, ready, leased, expired leases, dead-lettered and published events, plus oldest pending/ready age. It exposes no event payloads, tenant identifiers or broker details. Hosts map this snapshot to health endpoints and metrics systems; alert thresholds, polling cadence and approved retention/archival remain host responsibilities, subject to the audit-preservation and least-privilege rules in the PostgreSQL security runbook. Error text is bounded and must not contain credentials or payload secrets.

## Consequences

- Multiple workers can safely compete for events without a process-local lock.
- A worker that outlives its lease may still complete a broker publish, but its stale token cannot acknowledge the row; duplicate delivery remains possible and expected.
- Lease duration must exceed normal publisher latency or be extended by a future lease-renewal capability for long-running transports.
- The current dispatcher is synchronous and bounded; host scheduling, graceful shutdown, broker-specific ordering/partitioning, metric export and alert policy are not supplied by the domain/application modules. The adapter supplies a read-only aggregate health snapshot for hosts. Host authorization policy and authenticated actor resolution remain external responsibilities; the application use case guarantees authorization-before-persistence ordering.
- Event order is best-effort by availability/occurrence within each claim batch; global ordering across workers is not guaranteed.

## Verification

PostgreSQL integration tests cover exclusive claims, lease-token fencing, successful acknowledgement, retry scheduling, max-attempt dead-lettering, tenant-scoped audited redrive, exact idempotent replay, conflicting-key rejection, bounded keyset pagination, tenant isolation and metadata-only operator projections. Application tests cover deterministic capped backoff and authorization denial before persistence. CI evidence is required before declaring the latest increment verified.


### Trusted operator and worker contexts

`PostgresOutboxOperatorStore` and `PostgresOutboxOperatorReadStore` require `TrustedTenantContext`, reject tenant mismatches before SQL, and set `app.tenant_id` transaction-locally. `PostgresOutboxEventStore` and `PostgresOutboxOperationalReadStore` require `SystemWorkerContext` capability checks and verify that the active PostgreSQL `current_user` matches the dedicated worker role. The worker role must be isolated in a separate DataSource and limited to outbox SELECT/UPDATE; it must not access parcel or audit tables. The application tenant role retains atomic event insertion and tenant-authorized audited redrive. The custom tenant GUC is context propagation only, not a trusted database identity proof by itself.


The legacy `OutboxEventStore.redrive` entry point is retained only for source compatibility and now fails closed with `UnsupportedOperationException`. All recovery must pass through the authorized `OutboxRedriveUseCase`, which enforces tenant authorization, idempotency and atomic immutable audit evidence.
