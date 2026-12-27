# Real Estate — Ownership and Domain Boundaries

Status: initial domain boundary baseline; implementation status must be verified independently.

## 1. Purpose

Provide reusable, jurisdiction-neutral domain capabilities for representing and managing real property. The module is not a property marketplace, property-management suite, land registry, legal opinion engine, valuation authority, or generic asset ledger.

## 2. Core concepts to evaluate

- Property: a real-estate subject with stable identity and lifecycle.
- LandParcel: a legally or operationally defined land area; may have parent/child and historical relationships.
- Building: a constructed structure associated with one or more parcels.
- Unit: a separately identifiable part of a building or development, where the jurisdiction/business model supports it.
- PropertyComponent: a separately tracked physical or functional component.
- PropertyClassification: typed, extensible classification with jurisdiction/profile provenance.
- PropertyInterestReference: reference to ownership, leasehold, easement, mortgage, beneficial interest, possession, or other legally recognized interest; exact semantics are jurisdiction-specific.
- PropertyCondition / InspectionReference: condition observations and references to authoritative inspection evidence.
- PropertyValuationReference: appraisal/valuation reference with provider, method, currency, valuation date, validity, and source evidence; not a Finance ledger.
- PropertyAvailability: operational availability projection, not a replacement for Rent or Marketplace state.

These are candidate concepts, not a mandate to create one aggregate per noun. Choose aggregate boundaries from invariants and transaction needs.

## 3. Boundary matrix

| Concern | Owner | Real Estate integration |
|---|---|---|
| Party, person, organization, principal | Ecosystem / Identity | Stable references |
| Property, parcel, building, unit semantics | Real Estate | Owns |
| Generic asset lifecycle | Asset | Link/bridge where justified |
| Generic project lifecycle, tasks, milestones | Project | References |
| Development feasibility and land-to-project lifecycle | Development | References and events |
| Construction BOQ, site execution, variations, certification, HSE, QA/QC | Construction | References |
| Listings, storefronts, discovery, demand, matching, checkout | Marketplace | Publish authoritative property facts via contracts |
| Rental agreements and tenancy lifecycle | Rent | References property/unit |
| Document identity, immutable versions, storage | Document | Evidence references |
| Money, accounting, billing, payments, valuation postings | Finance | References/commands |
| Sales leads and customer relationships | CRM | References |
| Access policy and authorization | Security / Access Control | Authorization contracts |

## 4. Legal and verification semantics

Do not collapse these into a single `verified=true` flag:
- Document received and integrity checked.
- Document classification or authenticity reviewed.
- Ownership/interest evidence reviewed by an authorized professional.
- Parcel/building/unit identity reconciled.
- Encumbrance and dispute checks completed.
- Planning/zoning/permit checks completed.
- Operational inspection completed.
- Listing eligibility approved.

Each verification record should identify scope, subject revision, verifier/authority, method, evidence references, jurisdiction/profile, decision, reason, effective time, expiry/review time, and audit provenance. A verification decision is not a universal guarantee and must not be inferred from another verification category.

## 5. Important invariants

- Tenant ownership is enforced on aggregates, child records, references, and queries.
- A property may have multiple interests and stakeholders; do not equate a single registered contact with sole ownership.
- A parcel can exist without a building; a building may span parcels; units are optional and governed by explicit decomposition rules.
- Subdivision, amalgamation, boundary changes, and unit reconfiguration create revisioned history; do not overwrite prior legal/physical states.
- Operational availability is not legal ownership, and a listing is not proof of title.
- External registry and professional opinions are source-attributed evidence, not facts invented by this module.
- Money and financial obligations are delegated to Finance.

## 6. Integration patterns

Prefer stable identifiers, versioned APIs/events, explicit references, idempotent consumers, and anti-corruption adapters. Marketplace discovery projections must be non-authoritative and revalidate against Real Estate before material decisions. Cross-service workflows use durable process state and compensation/reconciliation, not assumed distributed transactions.

## 7. Open decisions before implementation

1. Reconcile Asset's canonical identity/lifecycle with property-specific identity and lifecycle.
2. Decide whether Property is the root aggregate or a registry of typed property subjects with separate parcel/building/unit aggregates.
3. Define jurisdiction/profile extension points without embedding one country's cadastral/legal model in the core.
4. Define authoritative availability ownership between Real Estate, Rent, Development, and Marketplace.
5. Define the evidence verification contract with Document and any future external registry integrations.

## 8. Accepted identity boundary

See [ADR-001](ADR-001-REAL-ESTATE-IDENTITY-BOUNDARIES.md). M1 uses distinct typed identities for land parcels, buildings and property units. It does not create a universal Property aggregate or duplicate generic Asset lifecycle. Asset association is optional and explicit. Parcel/building/unit relationship and aggregate invariants remain a subsequent design milestone.

## 9. Land Parcel aggregate checkpoint

The initial `LandParcel` aggregate is tenant-scoped and owns only the Real Estate record lifecycle. Its `RECORDED`, `ACTIVE`, and `RETIRED` states are operational record states, not legal/title/permit conclusions. External parcel references retain scheme, jurisdiction and issuing authority and remain unverified assertions until an explicit verification contract exists. See [ADR-002](ADR-002-LAND-PARCEL-AGGREGATE.md).

## 10. Geometry and area boundary

See [ADR-003](ADR-003-PARCEL-GEOMETRY-AND-AREA.md). The current Geo capability does not yet publish topology-aware parcel polygons. Foundation owns the shared `Quantity` and `Unit` primitives. Real Estate must not introduce an unqualified point-list polygon, a duplicate measurement abstraction, or an area calculation without explicit CRS, topology, precision, method and provenance semantics.

A geometry artifact or area measurement does not establish legal title, possession, survey authority, planning permission or cadastral acceptance.
