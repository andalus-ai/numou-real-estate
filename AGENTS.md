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
- Use forward-only migrations; never edit a migration already applied in a shared environment.
- Add domain, application, adapter, tenant-isolation, concurrency, idempotency, and migration tests appropriate to each change.
- Run affected tests and the supported repository reactor. Report exact commands and actual outcomes; never claim unexecuted tests passed.
- Do not silently weaken tests, security, tenant isolation, or invariants to obtain a green build.
- Do not merge PRs or make destructive changes without explicit authorization.
