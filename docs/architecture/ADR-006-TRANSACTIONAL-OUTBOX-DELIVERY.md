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
7. **No hidden broker dependency.** Real Estate exposes OutboxEventPublisher; the host supplies the broker adapter and invokes the dispatcher from its scheduler/worker lifecycle.
8. **Provider-neutral operational read model.** `OutboxOperationalReadStore` exposes aggregate-wide counts for pending, ready, leased, expired leases, dead-lettered and published events, plus oldest pending/ready age. It exposes no event payloads, tenant identifiers or broker details. Hosts map this snapshot to health endpoints and metrics systems; alert thresholds, polling cadence and retention/archival remain host responsibilities. Error text is bounded and must not contain credentials or payload secrets.

## Consequences

- Multiple workers can safely compete for events without a process-local lock.
- A worker that outlives its lease may still complete a broker publish, but its stale token cannot acknowledge the row; duplicate delivery remains possible and expected.
- Lease duration must exceed normal publisher latency or be extended by a future lease-renewal capability for long-running transports.
- The current dispatcher is synchronous and bounded; host scheduling, graceful shutdown, broker-specific ordering/partitioning, metric export and alert policy are not supplied by the domain/application modules. The adapter supplies a read-only aggregate health snapshot for hosts.
- Event order is best-effort by availability/occurrence within each claim batch; global ordering across workers is not guaranteed.

## Verification

PostgreSQL integration tests cover exclusive claims, lease-token fencing, successful acknowledgement, retry scheduling, max-attempt dead-lettering and operator redrive. Application tests cover deterministic capped backoff. CI evidence is required before declaring the implementation verified.
