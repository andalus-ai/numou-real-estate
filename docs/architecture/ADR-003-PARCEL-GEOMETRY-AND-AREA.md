# ADR-003: Parcel Geometry and Area Measurement Boundary

- **Status:** Accepted; Idrisi is the strategic geospatial platform. Parcel-specific API integration is deferred until its public contract is published.
- **Date:** 2026-12-28
- **Context:** Real Estate must consume geospatial capabilities without owning a competing spatial engine or coupling its domain to platform implementation details.

## Context

Idrisi (https://github.com/andalus-ai/idrisi) is the strategic, self-hosted, API-first geospatial platform for maps, spatial data, routing, geocoding and offline regional distribution. Its documented architecture uses PostgreSQL/PostGIS and mature geospatial engines behind provider-neutral service contracts.

The current Idrisi repository documents its platform architecture and ingestion/publication pipeline. It does not yet establish a stable, versioned parcel-boundary API contract for Real Estate consumers. A repository relationship or shared database technology is not itself a consumable domain contract.

Numou Geo is retained as the Numou-facing Idrisi SDK/client layer. Idrisi remains the strategic geospatial platform and system of record; Numou Geo is the supported client boundary for Numou consumers while its contracts evolve. Real Estate must not bypass the SDK/client to access Idrisi internals or its database.

Foundation already provides `Quantity(BigDecimal value, Unit unit)` and an extensible `Unit(code)`. It is the canonical shared measurement primitive; Real Estate must not create another quantity or unit abstraction.

## Decision

1. **Idrisi owns geospatial platform capabilities.** Spatial datasets, geometry processing, CRS transformation, spatial indexing, geocoding, routing, map/tile delivery and offline spatial distribution belong to Idrisi and its provider adapters.
2. **Use Numou Geo as the Idrisi SDK/client.** Keep the Numou Geo client as the integration boundary for Numou services. Idrisi owns the underlying geospatial platform capabilities; Real Estate must not import Idrisi implementation crates or connect directly to its database. Keep client usage behind Real Estate-owned adapter contracts so the SDK can evolve without leaking into domain/application code.
3. **Integrate through a versioned Idrisi API.** Real Estate must consume a published, versioned Idrisi API/SDK contract rather than importing Idrisi implementation crates, sharing its database schema, or duplicating PostGIS access. Until a parcel-boundary contract exists, geometry integration remains deferred.
4. **Real Estate owns parcel semantics and provenance.** Parcel-specific association, source authority, capture/effective time, review state, verification provenance and binding to a parcel revision remain Real Estate concerns. Idrisi owns geometry representation and spatial operations.
5. **Geometry is evidence, not a legal conclusion.** A boundary artifact, spatial query or successful geometry validation does not establish title, possession, planning permission, survey authority or cadastral acceptance.
6. **Area is a measurement, not a derived legal fact.** When area is recorded, use Foundation `Quantity` with an explicit unit code (for example `m²`), retain reported precision and capture source/method, measurement time, and whether it is reported, calculated, surveyed or registry-sourced. Do not silently convert or round.
7. **Keep reported and calculated area distinct.** A future calculation must identify its algorithm, CRS/ellipsoid assumptions, precision/error tolerance and treatment of holes/invalid geometry. Do not calculate cadastral area from an unqualified coordinate list.
8. **Geometry is optional for LandParcel.** A parcel may be registered before boundary evidence is available. Geometry capture and verification are separate capability lifecycles.
9. **Preserve provenance and versioning.** A future Idrisi geometry reference must carry a stable geometry/dataset identity, contract/schema version, CRS, source/version and integrity metadata sufficient to bind it to the correct parcel revision.

## Consequences

- Numou Geo remains the supported Numou-facing Idrisi SDK/client; keep it behind adapter boundaries.
- No geometry or PostGIS tables are added to the Real Estate persistence schema in this increment. Real Estate stores parcel identity, lifecycle, lineage and provenance; Idrisi remains the spatial system of record.
- Real Estate will not connect directly to Idrisi's PostgreSQL database. A public API/SDK and tenant/resource authorization contract must exist first.
- Foundation Quantity is the measurement value object; Real Estate owns measurement context and provenance, not generic unit conversion.
- Subdivision and amalgamation preserve source and successor parcel identities and historical relationships. They are not inferred from geometry edits alone.

## Acceptance criteria for a future Idrisi integration

- Idrisi publishes a versioned geometry API with supported geometry types, CRS and axis-order semantics, precision, topology validation, serialization and compatibility policy.
- Authorization and tenant/resource ownership propagation are explicit and testable.
- Contract tests cover invalid rings, holes, self-intersections, antimeridian and polar cases, precision and serialization round trips where applicable.
- Real Estate records geometry source/provenance and binds it to a specific parcel revision.
- Reported and calculated area remain distinct and preserve exact decimal precision.
- No legal/title conclusion is inferred from geometry or area.
- Consumer and adapter tests establish tenant isolation, immutable historical references and concurrency behavior.

## References

- [Idrisi](https://github.com/andalus-ai/idrisi) — strategic geospatial platform.\n- Numou Geo — Numou-facing Idrisi SDK/client layer.
- Numou Foundation Domain — canonical `Quantity` and `Unit`.
- [ADR-002: Land Parcel Aggregate](ADR-002-LAND-PARCEL-AGGREGATE.md)
