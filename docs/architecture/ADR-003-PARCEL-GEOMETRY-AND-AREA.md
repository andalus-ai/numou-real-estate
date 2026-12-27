# ADR-003: Parcel Geometry and Area Measurement Boundary

- **Status:** Accepted as a domain boundary decision; polygon implementation deferred.
- **Date:** 2026-12-28
- **Context:** The first LandParcel aggregate intentionally contains no geometry or area. Before adding either, the existing shared Geo and Foundation capabilities were audited.

## Context and audited contracts

The current Geo domain provides:
- `GeoPoint`: validated WGS84 latitude/longitude in decimal degrees, represented with Java `double`.
- `GeoBounds`, distance, radius and grid primitives.
- `GeoPolylineCodec`: precision-5 encoded polyline transport codec. Its documented quantization makes it unsuitable as lossless cadastral storage.

Geo does not currently provide a topology-aware polygon/multipolygon model, ring/hole semantics, polygon validity, CRS transformation, or parcel area calculation. A sequence of `GeoPoint` values is therefore not sufficient evidence of a valid parcel boundary.

Foundation already provides `Quantity(BigDecimal value, Unit unit)` and an extensible `Unit(code)`. Quantity rejects negative values and intentionally does not perform cross-unit conversion. It is the canonical shared measurement primitive; Real Estate must not create another quantity or unit abstraction.

## Decision

1. **No hand-rolled parcel polygon in Real Estate domain.** Do not represent cadastral boundaries as an unqualified `List<GeoPoint>`, a Geo polyline, or a bounding box.
2. **Geometry requires an explicit future Geo contract.** Before consuming polygon types, Geo must define geometry type, coordinate reference system (CRS), axis order, precision, ring closure, hole handling, validity rules, antimeridian behavior, topology operations, and serialization/versioning. A storage/provider adapter must preserve those semantics.
3. **Geometry is versioned evidence, not an implicit legal boundary.** A parcel boundary record must identify its source, CRS, representation/version, capture or effective time, and review/verification provenance. Surveyed, registry-sourced, digitized, and approximate boundaries must remain distinguishable.
4. **Area is a measurement, not a derived legal fact.** When area is recorded, use Foundation `Quantity` with an explicit unit code (for example `m²`), retain the reported precision, and capture source/method, measurement time, and whether it is reported, calculated, surveyed, or registry-sourced. Do not silently convert or round.
5. **Do not calculate cadastral area from GeoPoint lists.** A future area calculation must name its algorithm, CRS/ellipsoid assumptions, precision/error tolerance, and treatment of holes and invalid geometry. Calculated area must remain distinct from officially recorded area.
6. **Do not make geometry mandatory for LandParcel.** A parcel can be registered as a domain subject before boundary evidence is available. Geometry capture/verification is a separate capability lifecycle.
7. **Keep legal and operational meaning separate.** A boundary artifact, computed area, or successful geometry validation does not establish title, possession, planning permission, survey authority, or cadastral acceptance.

## Consequences

- No Geo dependency is added to `real-estate-domain` until Geo publishes a reviewed polygon contract and a consumer build proves compatibility.
- Foundation Quantity is the measurement value object; Real Estate owns measurement context and provenance, not generic unit conversion.
- Geometry payload storage may be delegated to Document or a dedicated spatial adapter. Real Estate should retain stable references and semantic metadata, not duplicate document/blob storage.
- Subdivision and amalgamation must preserve source and successor parcel identities and historical relationships. They must not be inferred from geometry edits alone.

## Acceptance criteria for a future implementation

- Geo publishes a versioned polygon/multipolygon contract with CRS and topology semantics.
- Contract tests cover invalid rings, holes, self-intersections, antimeridian and polar cases, precision, and serialization round trips.
- Real Estate records geometry source/provenance and binds it to a specific parcel revision.
- Reported and calculated area are represented distinctly and retain exact decimal precision.
- No legal/title conclusion is inferred from geometry or area.
- Consumer and adapter tests establish tenant isolation, immutable historical references, and concurrency behavior.

## References

- Numou Geo: `GeoPoint`, `GeoBounds`, `GeoPolylineCodec`, and spatial query contract.
- Numou Foundation Domain: `Quantity` and `Unit`.
- [ADR-002: Land Parcel Aggregate](ADR-002-LAND-PARCEL-AGGREGATE.md)
