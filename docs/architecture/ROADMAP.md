# Numou Real Estate Roadmap

Status: proposed sequencing; no implementation milestone is claimed complete.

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

## M2 — Property lifecycle and evidence
- Implement registration, classification, status transitions, revision history, and evidence references.
- Separate evidence receipt, verification, legal review, and operational inspection.
- Acceptance: tenant-isolated persistence, optimistic concurrency, immutable evidence references, audit and outbox tests.

## M3 — Property composition and interests
- Model parcel/building/unit relationships, subdivision/amalgamation and historical revisions.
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
