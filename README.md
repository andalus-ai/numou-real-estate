# Numou Real Estate

Industry-neutral real-estate domain capabilities for the Numou platform.

Numou Real Estate models land, parcels, buildings, units, property characteristics, tenure and ownership references, property lifecycle, and real-estate-specific relationships. It is reusable by property operators, developers, consultants, brokers, public-sector organizations, and other applications.

## Ownership

- Real Estate owns real-estate domain concepts and invariants: Property, LandParcel, Building, Unit, PropertyComponent, PropertyClassification, property condition, property lifecycle, and typed references to external legal/ownership evidence.
- Ecosystem/Party and Identity remain canonical for people, organizations, parties, and principals.
- Document owns document identity, immutable versions, storage, and evidence links. Real Estate stores document references and verification outcomes only where its own lifecycle requires them.
- Asset owns generic asset registration and lifecycle where applicable. Real Estate owns property-specific structure and semantics; integration must not create competing asset identity or accounting records.
- Project owns generic project identity and lifecycle. Development and Construction own their respective domain lifecycles.
- Marketplace owns listings, discovery, demand, matching, offers, and transaction orchestration. Real Estate provides authoritative property facts and availability constraints through contracts; it does not own marketplace checkout.
- Finance owns Money, valuation-related financial postings, billing, payment, and ledgers. Real Estate may store valuation references and non-authoritative appraisal snapshots, not a parallel ledger.
- Rent owns rental agreements and rental lifecycle. Real Estate supplies the referenced property/unit and its relevant attributes.

## Architecture

Keep domain, application, SPI/contracts, and adapters separated. Domain code must not depend on Quarkus, persistence, transport, cloud SDKs, or sibling adapter implementations. Cross-capability integration uses versioned public contracts and events; never share database tables or private classes.

All tenant-owned data and relationships must be tenant-scoped. Derive tenant and actor from trusted execution context. Use explicit lifecycle transitions, optimistic concurrency, idempotent commands, immutable revisions/evidence, and transactional outbox/inbox where side effects require durable delivery.

## Development

Read [AGENTS.md](AGENTS.md) and [ownership and boundaries](docs/architecture/OWNERSHIP-AND-BOUNDARIES.md) before implementation. The [roadmap](docs/architecture/ROADMAP.md) distinguishes planned work from verified implementation. PostgreSQL deployments must follow the [outbox security and retention runbook](docs/operations/POSTGRES-OUTBOX-SECURITY-AND-RETENTION.md).

No build, test, migration, publication, or production-readiness claim is valid until supported by executed evidence.
