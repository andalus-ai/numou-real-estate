# PostgreSQL Outbox Security and Retention Runbook

## Scope

This runbook applies to the PostgreSQL adapter tables introduced by V1–V4. It defines the minimum deployment posture for the outbox and its operator audit records. It does not create database roles automatically: role names, credentials, ownership and grants are environment-specific and must be applied by the deployment owner.

## Separate migration and runtime identities

Use at least two database identities:

- **Migration owner:** applies forward-only schema migrations and owns the schema/tables. Credentials are available only to the deployment/migration process.
- **Runtime adapter role:** used by the application connection pool. It must not own tables, schemas, sequences or migration objects and must not have DDL, role-management, TRUNCATE, or unrestricted delete privileges.

Example grant shape (replace the role placeholder and schema name for the deployment):

    GRANT USAGE ON SCHEMA public TO numou_real_estate_runtime;

    GRANT SELECT, INSERT, UPDATE ON public.real_estate_land_parcel
    TO numou_real_estate_runtime;

    GRANT SELECT, INSERT ON
      public.real_estate_parcel_lineage,
      public.real_estate_parcel_lineage_source,
      public.real_estate_parcel_lineage_successor,
      public.real_estate_parcel_transformation_idempotency
    TO numou_real_estate_runtime;

    GRANT SELECT, INSERT, UPDATE ON public.real_estate_outbox_event
    TO numou_real_estate_runtime;

    GRANT SELECT, INSERT ON public.real_estate_outbox_redrive_audit
    TO numou_real_estate_runtime;

    REVOKE DELETE, TRUNCATE, REFERENCES, TRIGGER ON
      public.real_estate_outbox_redrive_audit
    FROM numou_real_estate_runtime;

Do not grant the runtime role table ownership or membership in the migration-owner role. Verify effective privileges after deployment, including inherited role memberships and PUBLIC grants. The append-only rules in V3 suppress ordinary UPDATE/DELETE statements, but they are not a substitute for denying TRUNCATE and preventing the runtime role from changing table rules or ownership.

The runtime adapter needs SELECT/INSERT/UPDATE on the outbox event table for claim, acknowledgement, retry and redrive operations. The audit table is intentionally SELECT/INSERT only. Do not grant direct UPDATE/DELETE/TRUNCATE on audit evidence.

## Tenant isolation

All current adapter reads and writes include explicit tenant predicates, and tenant-bearing relationships use composite keys/foreign keys where applicable. Operator inspection additionally authorizes the trusted host tenant/actor before querying and verifies that query tenant matches the trusted tenant.

**Row-level security is not enabled by V1–V4.** Do not enable RLS as a deployment toggle alone: the host must first propagate authenticated tenant context into every transaction on the same connection (including parcel operations, outbox workers, redrive, health/maintenance paths) and the adapter must set/reset that context safely under connection pooling. A follow-up ADR and integration suite must prove fail-closed behavior, pool context isolation, worker tenant scope, and migration-owner bypass policy before RLS is enabled.

Until then:
- never accept tenant identity from an untrusted request body;
- resolve tenant and actor from authenticated host context;
- keep all SQL tenant predicates;
- do not expose global dead-letter or redrive-history queries;
- keep broker worker identity separate from tenant authorization.

## Outbox and audit retention

Do not apply a generic time-to-live delete to the outbox tables.

- Published outbox rows may be considered for archival only after the host-defined replay, reconciliation, incident-response and backup windows have elapsed.
- Dead-letter rows must remain available until resolved and explicitly archived under an approved operational process.
- Redrive audit evidence is append-only and has no automatic expiry. Retain it according to the organization's legal, contractual and audit policy.
- V3 intentionally adds a restrictive foreign key from redrive audit to the outbox event. An event referenced by audit evidence cannot be deleted independently. Any future archival design must preserve referential evidence, for example by coordinated archival into a separately controlled immutable archive with verified counts/checksums and an approved migration procedure.
- Never silently prune audit rows to make event deletion succeed. Do not alter or drop the V3 audit rules as a retention shortcut.

Record a retention decision before production: published-event minimum age, dead-letter retention, audit retention, archive destination, encryption/key ownership, access roles, restore objective, and approval authority. The host owns scheduled maintenance; this module does not delete data automatically.

## Backup, restore and recovery

1. Include parcel, lineage, idempotency, outbox and redrive-audit tables in the same consistent backup policy.
2. Encrypt backups and restrict restore access to the migration/operations authority.
3. Test point-in-time recovery and a full restore in an isolated environment before production launch and on a recurring schedule.
4. After restore, verify row counts, tenant-scoped foreign-key integrity, audit immutability rules, indexes and migration version before starting dispatchers.
5. Keep dispatchers stopped during restore/reconciliation. Resume only after confirming broker deduplication by stable event ID; delivery is at-least-once.
6. Preserve redrive audit evidence and investigate any mismatch before allowing operator recovery.

## Operational verification checklist

- [ ] Runtime role is not table/schema owner and has no DDL, role-management or TRUNCATE privilege.
- [ ] Audit table has runtime SELECT/INSERT only; effective inherited privileges are checked.
- [ ] V3 append-only rules exist and are owned by the migration identity.
- [ ] V4 tenant-scoped dead-letter and redrive-history indexes exist.
- [ ] All application-facing tenant/actor values come from trusted host security context.
- [ ] Retention periods and archive approvals are documented.
- [ ] Backup restore and outbox replay/deduplication have been exercised.
- [ ] RLS is either deliberately deferred (current baseline) or introduced through a separately reviewed ADR and complete adapter support.

## Ownership

The host deployment owns role creation, credential rotation, grants, tenant authentication context, RLS rollout, retention schedules, archive storage, backup/restore and alerting. Real Estate owns the adapter SQL contracts and tests that enforce its tenant predicates and metadata boundaries.

## Tenant operator and system-worker database identities

Tenant-facing parcel and outbox operator adapters require a host implementation of `TrustedTenantContext`. The tenant must come from authenticated host execution context, not request DTOs, message payloads or caller-controlled headers. Parcel writes, audited redrive and operator inspection set `app.tenant_id` transaction-locally and reject explicit tenant values that differ from the trusted context. Do not use session-level `SET` with pooled connections.

Outbox dispatch and aggregate health reads are privileged system operations, not tenant requests. They require `SystemWorkerContext` capability checks and a dedicated PostgreSQL login role. The adapter verifies `current_user` against the configured worker role before each privileged operation. Provision a dedicated role (default name `numou_real_estate_outbox_worker`) with only the permissions required for outbox dispatch and operational reads; it must not own tables, have `BYPASSRLS`, or have parcel, lineage, idempotency or redrive-audit privileges. The worker role requires SELECT/UPDATE on `real_estate_outbox_event`; it does not need INSERT, DELETE, TRUNCATE or DDL. The tenant application role remains responsible for inserting outbox events atomically with parcel changes and for authorized, audited redrive.

The test database user is explicitly configured as the expected worker role only in integration tests. Production must configure a separate DataSource/credential for the worker adapter and supply a host authorization implementation that validates the workload identity and requested capability.

The `app.tenant_id` custom setting is transaction-local context propagation, not a cryptographic identity proof: PostgreSQL custom GUC values can be set by a database role that has ordinary SQL access. Any future RLS design that must resist a compromised application role must bind tenant identity to a database-verifiable principal or a protected context-establishment mechanism. Do not treat a caller-set GUC alone as a security boundary against a malicious runtime role.
